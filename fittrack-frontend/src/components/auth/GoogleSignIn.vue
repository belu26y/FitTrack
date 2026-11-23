<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { configureGoogle, loadGoogle } from '../../api/google'
import { ApiError, post } from '../../api/client'
import { useAuthStore } from '../../stores/auth'
import type { GoogleCredential } from '../../types/google'
const { t, locale } = useI18n()
const router = useRouter()
const auth = useAuthStore()
const props = defineProps<{ linking?: boolean }>()
const password = ref('')
const linkPending = ref(false)
const linked = ref(false)
let linkRequested = false
const clientId = import.meta.env.VITE_GOOGLE_CLIENT_ID?.trim()
const container = ref<HTMLElement | null>(null)
const status = ref(clientId ? 'google.loading' : 'google.unconfigured')
const failed = ref(false)
let alive = true
let detach: (() => void) | undefined
let timer: ReturnType<typeof setTimeout> | undefined
let rendering = 0
async function credential(response: GoogleCredential) {
  if (!alive || auth.loading || linkPending.value || (props.linking && (!linkRequested || !password.value))) return
  linkRequested = false
  clearTimeout(timer)
  if (!response.credential) { status.value = 'google.failed'; failed.value = true; return }
  status.value = 'google.signingIn'; failed.value = false
  try {
    if (props.linking) {
      linkPending.value = true
      const options = post({ contrasena: password.value, idToken: response.credential })
      password.value = ''
      await auth.authorized<void>('/api/v1/usuarios/google/vincular', options)
      linked.value = true
      status.value = 'google.linked'
      return
    }
    await auth.loginGoogle(response.credential)
    if (alive && auth.authenticated) await router.replace('/app')
  } catch (error) {
    if (alive) {
      status.value = error instanceof ApiError && error.status === 409
        ? props.linking ? 'google.linkConflict' : 'google.conflict'
        : props.linking && error instanceof ApiError && error.status === 403 ? 'google.linkPasswordFailed' : 'google.failed'
      failed.value = true
    }
  } finally { linkPending.value = false }
}
function clicked() {
  linkRequested = props.linking === true && !!password.value
  clearTimeout(timer)
  status.value = 'google.waiting'; failed.value = false
  // GIS popup cancellation has no error callback; keep local login available.
  timer = setTimeout(() => {
    linkRequested = false
    password.value = ''
    if (alive) { status.value = 'google.incomplete'; failed.value = true }
  }, 60000)
}
async function render() {
  if (!clientId) return
  const current = ++rendering
  failed.value = false; status.value = 'google.loading'
  try {
    const api = await loadGoogle()
    if (!alive || current !== rendering || !container.value) return
    detach?.()
    detach = configureGoogle(api, clientId, response => { void credential(response) })
    container.value.replaceChildren()
    api.renderButton(container.value, { type: 'standard', theme: 'outline', size: 'large', text: 'continue_with', locale: locale.value, width: 232, click_listener: clicked })
    status.value = ''
  } catch { if (alive && current === rendering) { status.value = 'google.unavailable'; failed.value = true } }
}
onMounted(() => { void render() })
watch(locale, () => { void render() })
onUnmounted(() => { alive = false; rendering++; detach?.(); clearTimeout(timer) })
</script>
<template>
  <div class="google-signin">
    <label v-if="props.linking && clientId && !linked">
      {{ t('google.linkPassword') }}
      <input v-model="password" type="password" autocomplete="current-password" maxlength="256" :disabled="linkPending">
    </label>
    <button v-if="!clientId" class="google" type="button" disabled>
      {{ t('login.google') }}
    </button>
    <div
      v-else v-show="!linked" ref="container" class="google-button"
      :inert="auth.loading || linkPending || (props.linking && !password)" :aria-busy="auth.loading || linkPending"
    />
    <p v-if="status" :class="failed ? 'error' : 'session-note'" role="status">
      {{ t(status) }}
    </p>
    <button v-if="clientId && failed" class="text-button" type="button" :disabled="auth.loading" @click="render">
      {{ t('google.retry') }}
    </button>
  </div>
</template>
