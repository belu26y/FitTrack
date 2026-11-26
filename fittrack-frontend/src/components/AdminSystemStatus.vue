<script setup lang="ts">
import { computed, onUnmounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { ApiError } from '../api/client'
import { useAuthStore } from '../stores/auth'

const { t, locale } = useI18n()
const auth = useAuthStore()
const states = ['OPERATIVO', 'PROBLEMAS', 'NO_DISPONIBLE', 'SIN_VERIFICAR'] as const
const reasons = ['RESPUESTA', 'CONEXION', 'TIEMPO', 'SIN_ACCESO', 'RESPUESTA_INVALIDA'] as const
type Check = { estado: typeof states[number]; motivo: typeof reasons[number] }
type Component = 'backend' | 'baseDatos' | 'ia'
const unchecked: Check = { estado: 'SIN_VERIFICAR', motivo: 'RESPUESTA_INVALIDA' }
const checks = ref<Record<Component, Check>>({ backend: unchecked, baseDatos: unchecked, ia: unchecked })
const checkedAt = ref<Date>(), loading = ref(false)
const local = ['localhost', '127.0.0.1', '[::1]'].includes(window.location.hostname)
const dateText = computed(() => checkedAt.value && new Intl.DateTimeFormat(locale.value, {
  dateStyle: 'medium', timeStyle: 'medium',
}).format(checkedAt.value))
const controller = new AbortController()
onUnmounted(() => controller.abort())

const icons = {
  web: 'M3 4h18v14H3zM3 8h18m-11 13h4',
  backend: 'M3 4h18v6H3zm0 10h18v6H3zM6 7h1m-1 10h1',
  baseDatos: 'M4 6c0-4 16-4 16 0s-16 4-16 0v12c0 4 16 4 16 0V6M4 12c0 4 16 4 16 0',
  ia: 'M12 2v6m0 8v6M2 12h6m8 0h6m-5-5-2 2m-6 6-2 2m0-10 2 2m6 6 2 2',
}
function check(value: unknown): Check {
  if (!value || typeof value !== 'object') return unchecked
  const candidate = value as Check
  return states.includes(candidate.estado) && reasons.includes(candidate.motivo) ? candidate : unchecked
}
function description(component: Component) {
  const result = checks.value[component]
  return t(result.estado === 'OPERATIVO' ? 'adminStatus.' + component + 'Ok'
    : result.estado === 'NO_DISPONIBLE' ? 'adminStatus.refused' : 'adminStatus.' + result.motivo)
}
async function refresh() {
  if (loading.value) return
  loading.value = true
  try {
    const result = await auth.authorized<Partial<Record<Component, unknown>> & { comprobadoEn?: string }>(
      '/api/v1/admin/estado', { signal: controller.signal },
    )
    if (controller.signal.aborted) return
    checks.value = { backend: check(result?.backend), baseDatos: check(result?.baseDatos), ia: check(result?.ia) }
    const timestamp = Date.parse(result?.comprobadoEn ?? '')
    checkedAt.value = new Date(Number.isFinite(timestamp) ? timestamp : Date.now())
  } catch (error) {
    if (controller.signal.aborted) return
    const unauthorized = error instanceof ApiError && [401, 403].includes(error.status)
    const backend: Check = unauthorized ? { estado: 'SIN_VERIFICAR', motivo: 'SIN_ACCESO' }
      : { estado: 'PROBLEMAS', motivo: error instanceof ApiError && error.status === 504 ? 'TIEMPO' : 'CONEXION' }
    const dependent: Check = { estado: 'SIN_VERIFICAR', motivo: unauthorized ? 'SIN_ACCESO' : 'CONEXION' }
    checks.value = { backend, baseDatos: dependent, ia: dependent }
    checkedAt.value = new Date()
  } finally { loading.value = false }
}
void refresh()
</script>

<template>
  <section aria-labelledby="system-status-title">
    <header class="status-header">
      <div>
        <h2 id="system-status-title">
          {{ t('admin.system') }}
        </h2>
        <p>{{ t(local ? 'adminStatus.local' : 'adminStatus.remote') }}</p>
      </div>
      <button type="button" class="primary" :aria-busy="loading" :disabled="loading" @click="refresh">
        {{ t(loading ? 'adminStatus.checking' : 'adminStatus.refresh') }}
      </button>
    </header>
    <p role="status">
      {{ loading ? t('adminStatus.checking') : dateText ? t('adminStatus.lastCheck', { date: dateText }) : '' }}
    </p>
    <div class="status-cards" :aria-busy="loading">
      <article v-for="component in (['web', 'backend', 'baseDatos', 'ia'] as const)" :key="component" class="flow-panel status-card">
        <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="1.7" aria-hidden="true"><path :d="icons[component]" /></svg>
        <h3>{{ t('adminStatus.' + component) }}</h3>
        <strong :data-state="component === 'web' ? 'OPERATIVO' : checks[component].estado">
          {{ t('adminStatus.' + (component === 'web' ? 'OPERATIVO' : checks[component].estado)) }}
        </strong>
        <p>{{ component === 'web' ? t('adminStatus.webScope') : description(component) }}</p>
      </article>
    </div>
  </section>
</template>

<style scoped>
.status-header { display:flex; flex-wrap:wrap; align-items:center; justify-content:space-between; gap:1rem; }
.status-header p,.status-card p { color:var(--muted); }
.status-cards { display:grid; grid-template-columns:repeat(auto-fit,minmax(min(100%, 15rem),1fr)); gap:1rem; margin-bottom:1.5rem; }
.status-card { margin:0; }
.status-card svg { color:var(--accent); }
.status-card p { margin:.5rem 0 0; }
.status-card strong { border-inline-start:3px solid var(--line); padding-inline-start:.5rem; }
.status-card strong[data-state="OPERATIVO"] { border-color:var(--success); }
.status-card strong[data-state="PROBLEMAS"],.status-card strong[data-state="NO_DISPONIBLE"] { border-color:var(--danger); }
</style>
