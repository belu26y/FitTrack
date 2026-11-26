<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import AuthLayout from '../layouts/AuthLayout.vue'
import PasswordField from '../components/auth/PasswordField.vue'
import ResendVerification from '../components/auth/ResendVerification.vue'
import GoogleSignIn from '../components/auth/GoogleSignIn.vue'
import AppToast from '../components/common/AppToast.vue'
import { fragmentToken, normalizePassword, recoverPassword, register, resetPassword, validEmail, passwordRequirements } from '../api/account'
import { ApiError } from '../api/client'
import { useAuthStore } from '../stores/auth'
import { useToastStore } from '../stores/toast'
const props = defineProps<{ mode: 'register' | 'recover' | 'reset' }>()
const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const toast = useToastStore()
const email = ref('')
const emailInput = ref<HTMLInputElement>()
const password = ref('')
const confirmation = ref('')
const requirements = computed(() => passwordRequirements(password.value))
const loading = ref(false)
const error = ref('')
const success = ref(false)
const recoveryCooldowns = reactive(new Map<string, number>())
const recoveryAddress = computed(() => email.value.trim().toLowerCase())
const limitedUntil = ref(0)
const now = ref(Date.now())
const remaining = computed(() => Math.max(0, Math.ceil((Math.max(limitedUntil.value, recoveryCooldowns.get(recoveryAddress.value) ?? 0) - now.value) / 1000)))
let cooldown = 60
let mounted = true
let ticker: ReturnType<typeof setInterval> | undefined
onUnmounted(() => { mounted = false; clearInterval(ticker) })
function waitForRecovery(seconds: number, limited = false) {
  now.value = Date.now()
  const deadline = now.value + seconds * 1000
  if (limited) limitedUntil.value = deadline
  else recoveryCooldowns.set(recoveryAddress.value, deadline)
  if (!ticker) ticker = setInterval(() => {
    now.value = Date.now()
    for (const [address, until] of recoveryCooldowns) if (until <= now.value) recoveryCooldowns.delete(address)
    if (!recoveryCooldowns.size && limitedUntil.value <= now.value) { clearInterval(ticker); ticker = undefined }
  }, 1000)
}
async function editEmail() {
  success.value = false
  error.value = ''
  if (toast.message === 'account.recoverResent') toast.clear()
  await nextTick()
  emailInput.value?.focus()
}
let token = props.mode === 'reset' ? fragmentToken(route.hash) : ''
onMounted(() => { if (props.mode === 'reset') { void router.replace({ path: route.path, query: route.query, hash: '' }); if (!token) error.value = 'account.tokenInvalid' } })
async function submit() {
  if (loading.value || (props.mode === 'recover' && remaining.value)) return
  error.value = ''
  if (props.mode === 'recover' && toast.message === 'account.recoverResent') toast.clear()
  if (props.mode !== 'reset' && !validEmail(email.value)) { error.value = 'account.emailInvalid'; return }
  if (props.mode !== 'recover') {
    if (props.mode === 'reset' && !token) { error.value = 'account.tokenInvalid'; return }
    const missing = Object.entries(requirements.value).find(([, met]) => !met)
    if (missing) { error.value = `account.missing.${missing[0]}`; return }
    if (normalizePassword(password.value) !== normalizePassword(confirmation.value)) { error.value = 'account.mismatch'; return }
  }
  loading.value = true
  try {
    if (props.mode === 'register') await register(email.value.trim(), normalizePassword(password.value))
    else if (props.mode === 'recover') {
      const result = await recoverPassword(email.value.trim())
      if (!mounted) return
      if (result?.esperaSegundos && Number.isSafeInteger(result.esperaSegundos) && result.esperaSegundos > 0) cooldown = result.esperaSegundos
      waitForRecovery(cooldown)
      if (success.value) toast.show('account.recoverResent', 3000)
    }
    else { await resetPassword(token, normalizePassword(password.value)); token = ''; auth.clearSession() }
    success.value = true
  } catch (cause) {
    if (props.mode === 'recover' && cause instanceof ApiError && cause.status === 429) {
      if (mounted) waitForRecovery(cause.retryAfter ?? cooldown, true)
      error.value = 'account.recoverLimited'
      return
    }
    error.value = cause instanceof ApiError && cause.status < 500 && (props.mode !== 'recover' || cause.status !== 0)
      ? (props.mode === 'register' ? 'account.registerError' : props.mode === 'reset' ? 'account.resetError' : 'account.requestError')
      : 'errors.connection'
  } finally { loading.value = false; password.value = ''; confirmation.value = '' }
}
</script>
<template>
  <AuthLayout :title="t(`account.${mode}Title`)" :subtitle="t(`account.${mode}Subtitle`)">
    <div v-if="success" class="account-result" role="status">
      <h3>{{ t(`account.${mode}Success`) }}</h3><p>{{ t(`account.${mode}Result`) }}</p>
    </div>
    <form v-else novalidate :aria-busy="loading" @submit.prevent="submit">
      <template v-if="mode !== 'reset'">
        <label for="account-email">{{ t('login.email') }}</label><input id="account-email" ref="emailInput" v-model="email" type="email" autocomplete="email" inputmode="email" maxlength="150" required :disabled="loading" :aria-invalid="!!error" :aria-describedby="error ? 'account-error' : undefined">
      </template>
      <template v-if="mode !== 'recover'">
        <div id="password-policy" class="password-policy">
          <ul class="password-requirements">
            <li v-for="(met, requirement) in requirements" :key="requirement" :class="{ satisfied: met }">
              <span aria-hidden="true">{{ met ? '✓' : '○' }}</span>
              <span class="sr-only">{{ t(met ? 'account.requirementMet' : 'account.requirementMissing') }}</span>
              {{ t(`account.requirements.${requirement}`) }}
            </li>
          </ul>
        </div>
        <PasswordField v-model="password" :label="t(mode === 'reset' ? 'account.newPassword' : 'login.password')" :disabled="loading" :invalid="!!error" :describedby="error ? 'password-policy account-error' : 'password-policy'" />
        <PasswordField v-model="confirmation" :label="t('account.confirmPassword')" :disabled="loading" :invalid="!!error" :describedby="error ? 'account-error' : undefined" />
      </template>
      <p v-if="error" id="account-error" class="error" role="alert">
        {{ t(error) }}
      </p>
      <button class="primary submit" type="submit" :aria-busy="loading" :disabled="loading || (mode === 'recover' && remaining > 0)">
        {{ t(loading ? 'account.processing' : `account.${mode}Submit`) }}
      </button>
    </form>
    <template v-if="mode === 'recover'">
      <p v-if="success && error" class="error" role="alert">
        {{ t(error) }}
      </p>
      <p v-if="remaining" id="recovery-wait">
        {{ t('account.recoverWait', remaining) }}
      </p>
      <div v-if="success" class="profile-actions" :aria-busy="loading">
        <button type="button" class="primary" :aria-busy="loading" :disabled="loading || remaining > 0" :aria-describedby="remaining ? 'recovery-wait' : undefined" @click="submit">
          {{ t(loading ? 'account.recoverSending' : 'account.recoverResend') }}
        </button>
        <button type="button" class="secondary" :disabled="loading" @click="editEmail">
          {{ t('account.recoverEditEmail') }}
        </button>
      </div>
      <AppToast />
    </template>
    <GoogleSignIn v-if="mode === 'register' && !success" />
    <ResendVerification v-if="mode === 'register' && success" :initial-email="email" />
    <p class="auth-links">
      <RouterLink to="/login">{{ t('account.backLogin') }}</RouterLink><RouterLink v-if="mode === 'reset' && error" to="/recuperar-contrasena">{{ t('account.newLink') }}</RouterLink>
    </p>
  </AuthLayout>
</template>
