<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import AuthLayout from '../layouts/AuthLayout.vue'
import PasswordField from '../components/auth/PasswordField.vue'
import ResendVerification from '../components/auth/ResendVerification.vue'
import GoogleSignIn from '../components/auth/GoogleSignIn.vue'
import { fragmentToken, normalizePassword, recoverPassword, register, resetPassword, validEmail, passwordRequirements } from '../api/account'
import { ApiError } from '../api/client'
import { useAuthStore } from '../stores/auth'
const props = defineProps<{ mode: 'register' | 'recover' | 'reset' }>()
const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const email = ref('')
const password = ref('')
const confirmation = ref('')
const requirements = computed(() => passwordRequirements(password.value))
const loading = ref(false)
const error = ref('')
const success = ref(false)
let token = props.mode === 'reset' ? fragmentToken(route.hash) : ''
onMounted(() => { if (props.mode === 'reset') { void router.replace({ path: route.path, query: route.query, hash: '' }); if (!token) error.value = 'account.tokenInvalid' } })
async function submit() {
  if (loading.value) return
  error.value = ''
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
    else if (props.mode === 'recover') await recoverPassword(email.value.trim())
    else { await resetPassword(token, normalizePassword(password.value)); token = ''; auth.clearSession() }
    success.value = true
  } catch (cause) {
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
        <label for="account-email">{{ t('login.email') }}</label><input id="account-email" v-model="email" type="email" autocomplete="email" inputmode="email" maxlength="150" required :disabled="loading" :aria-invalid="!!error" :aria-describedby="error ? 'account-error' : undefined">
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
      <button class="primary submit" type="submit" :disabled="loading">
        {{ t(loading ? 'account.processing' : `account.${mode}Submit`) }}
      </button>
    </form>
    <GoogleSignIn v-if="mode === 'register' && !success" />
    <ResendVerification v-if="mode === 'register' && success" :initial-email="email" />
    <p class="auth-links">
      <RouterLink to="/login">{{ t('account.backLogin') }}</RouterLink><RouterLink v-if="mode === 'reset' && error" to="/recuperar-contrasena">{{ t('account.newLink') }}</RouterLink>
    </p>
  </AuthLayout>
</template>
