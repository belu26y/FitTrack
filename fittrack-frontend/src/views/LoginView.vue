<script setup lang="ts">
import { ref } from 'vue'
import AuthLayout from '../layouts/AuthLayout.vue'
import ResendVerification from '../components/auth/ResendVerification.vue'
import GoogleSignIn from '../components/auth/GoogleSignIn.vue'
import AppToast from '../components/common/AppToast.vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
import { useIdleStore } from '../stores/idle'
import { ApiError, post, request } from '../api/client'
import { validEmail } from '../api/account'
import { useToastStore } from '../stores/toast'
const { t } = useI18n()
const router = useRouter()
const auth = useAuthStore()
const idle = useIdleStore()
const correo = ref('')
const contrasena = ref('')
const visible = ref(false)
const validation = ref('')
const pendingEmail = ref('')
const toast = useToastStore()
const limited = ref(false), dialog = ref<HTMLDialogElement>(), helpEmail = ref(''), description = ref('')
const sending = ref(false), helpError = ref('')
function openHelp() {
  helpEmail.value = correo.value.trim()
  helpError.value = ''
  dialog.value?.showModal()
}
function dismissHelp() { if (!sending.value) dialog.value?.close() }
async function sendHelp() {
  if (sending.value) return
  if (!validEmail(helpEmail.value) || !description.value.trim()) { helpError.value = 'support.invalid'; return }
  sending.value = true; helpError.value = ''
  try {
    await request('/api/v1/ayuda', post({ correo: helpEmail.value.trim(), descripcion: description.value.trim() }))
    description.value = ''
    dialog.value?.close()
    toast.show('support.sent')
  } catch (cause) {
    helpError.value = cause instanceof ApiError && cause.status === 429 ? 'support.limited' : 'support.error'
  } finally { sending.value = false }
}
async function submit() {
  if (auth.loading) return
  validation.value = ''
  pendingEmail.value = ''
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(correo.value.trim()) || correo.value.trim().length > 150 || !contrasena.value || contrasena.value.length > 256) { validation.value = 'errors.validation'; return }
  try {
    await auth.login({ correo: correo.value.trim(), contrasena: contrasena.value, dispositivo: 'FitTrack Web' })
    contrasena.value = ''
    if (auth.authenticated) await router.replace('/app')
  } catch (cause) {
    contrasena.value = ''
    if (cause instanceof ApiError && cause.codigo === 'EMAIL_NOT_VERIFIED') pendingEmail.value = correo.value.trim()
    limited.value = cause instanceof ApiError && cause.status === 429
  }
}
</script>
<template>
  <AuthLayout class="login-page" :title="t('login.welcome')" :subtitle="t('login.subtitle')">
    <p v-if="idle.timedOut" class="idle-message" role="status">
      {{ t('idle.closed') }}
    </p>
    <form novalidate :aria-busy="auth.loading" @input="pendingEmail = ''" @submit.prevent="submit">
      <label for="correo">{{ t('login.email') }}</label><input id="correo" v-model="correo" name="correo" type="email" autocomplete="username" inputmode="email" maxlength="150" required :disabled="auth.loading" :aria-invalid="!!validation" :aria-describedby="validation || auth.error ? 'auth-error' : undefined" :placeholder="t('login.emailPlaceholder')">
      <label for="contrasena">{{ t('login.password') }}</label><div class="password-field">
        <input id="contrasena" v-model="contrasena" name="contrasena" :type="visible ? 'text' : 'password'" autocomplete="current-password" maxlength="256" required :disabled="auth.loading" :aria-invalid="!!validation" :aria-describedby="validation || auth.error ? 'auth-error' : undefined"><button type="button" :aria-pressed="visible" :disabled="auth.loading" @click="visible = !visible">
          {{ t(visible ? 'login.hide' : 'login.show') }}
        </button>
      </div>
      <p v-if="validation || auth.error" id="auth-error" class="error" role="alert">
        {{ t(validation || (pendingEmail ? 'errors.emailNotVerified' : limited ? 'support.loginLimited' : auth.error)) }}
      </p>
      <button class="primary submit" type="submit" :aria-busy="auth.loading" :disabled="auth.loading">
        {{ t(auth.loading ? 'login.submitting' : 'login.submit') }}<span aria-hidden="true">↗</span>
      </button>
    </form>
    <button v-if="limited" type="button" class="secondary" aria-haspopup="dialog" @click="openHelp">
      {{ t('support.contact') }}
    </button>
    <dialog ref="dialog" class="finish-dialog" aria-labelledby="help-title" @cancel.prevent="dismissHelp">
      <h2 id="help-title">
        {{ t('support.contact') }}
      </h2>
      <form :aria-busy="sending" @submit.prevent="sendHelp">
        <label for="help-email">{{ t('login.email') }}</label>
        <input id="help-email" v-model="helpEmail" type="email" maxlength="150" required autofocus :disabled="sending">
        <label for="help-description">{{ t('support.description') }}</label>
        <textarea id="help-description" v-model="description" rows="4" maxlength="1000" required :disabled="sending" aria-describedby="help-privacy" />
        <p id="help-privacy">
          {{ t('support.privacy') }}
        </p>
        <p v-if="helpError" role="alert" class="error">
          {{ t(helpError) }}
        </p>
        <div class="finish-actions">
          <button type="button" class="secondary" :disabled="sending" @click="dismissHelp">
            {{ t('ex.cancel') }}
          </button>
          <button type="submit" class="primary" :aria-busy="sending" :disabled="sending">
            {{ t(sending ? 'account.recoverSending' : 'support.send') }}
          </button>
        </div>
      </form>
    </dialog>
    <AppToast v-if="limited" />
    <ResendVerification v-if="pendingEmail" :initial-email="pendingEmail" />
    <div class="divider">
      <span>{{ t('login.or') }}</span>
    </div><GoogleSignIn />
    <p class="auth-links">
      <RouterLink to="/registro">{{ t('account.registerTitle') }}</RouterLink><RouterLink to="/recuperar-contrasena">{{ t('account.recoverTitle') }}</RouterLink>
    </p>
    <p class="session-note">
      {{ t('login.sessionNote') }}
    </p>
  </AuthLayout>
</template>
