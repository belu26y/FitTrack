<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { configureGoogle, loadGoogle } from '../../api/google'
import { ApiError } from '../../api/client'
import { useAuthStore } from '../../stores/auth'
import type { GoogleCredential } from '../../types/google'
const { t, locale } = useI18n()
const router = useRouter()
const auth = useAuthStore()
const clientId = import.meta.env.VITE_GOOGLE_CLIENT_ID?.trim()
const container = ref<HTMLElement | null>(null)
const status = ref(clientId ? 'google.loading' : 'google.unconfigured')
const failed = ref(false)
let alive = true
let detach: (() => void) | undefined
let timer: ReturnType<typeof setTimeout> | undefined
let rendering = 0
async function credential(response: GoogleCredential) {
  if (!alive || auth.loading) return
  clearTimeout(timer)
  if (!response.credential) { status.value = 'google.failed'; failed.value = true; return }
  status.value = 'google.signingIn'; failed.value = false
  try {
    await auth.loginGoogle(response.credential)
    if (alive && auth.authenticated) await router.replace('/app')
  } catch (error) {
    if (alive) {
      status.value = error instanceof ApiError && error.status === 409 ? 'google.conflict' : 'google.failed'
      failed.value = true
    }
  }
}
function clicked() {
  clearTimeout(timer)
  status.value = 'google.waiting'; failed.value = false
  // GIS popup cancellation has no error callback; keep local login available.
  timer = setTimeout(() => { if (alive) { status.value = 'google.incomplete'; failed.value = true } }, 60000)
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
    <button v-if="!clientId" class="google" type="button" disabled>
      {{ t('login.google') }}
    </button>
    <div v-else ref="container" class="google-button" :inert="auth.loading" :aria-busy="auth.loading"></div>
    <p v-if="status" :class="failed ? 'error' : 'session-note'" role="status">
      {{ t(status) }}
    </p>
    <button v-if="clientId && failed" class="text-button" type="button" :disabled="auth.loading" @click="render">
      {{ t('google.retry') }}
    </button>
  </div>
</template>
