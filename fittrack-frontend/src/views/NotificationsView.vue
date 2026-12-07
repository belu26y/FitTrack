<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import AppLayout from '../layouts/AppLayout.vue'
import { getNotifications, periodSummary, notificationTrend, getRecoveryPreference, saveRecoveryPreference, readNotification, readAllNotifications, type Notification, type NotificationPage } from '../api/notifications'
import { useNotificationsStore } from '../stores/notifications'
import ExerciseIcon from '../components/ExerciseIcon.vue'
import { automaticIcon } from '../types/exercise-icons'
const { t, te, locale } = useI18n(), store = useNotificationsStore()
const data = ref<NotificationPage>(), loading = ref(true), error = ref(false), saving = ref(false), page = ref(0)
const recovery = ref<boolean>(), recoverySaving = ref(false), recoveryError = ref(false)
const summaries = computed(() => Object.fromEntries((data.value?.contenido ?? []).map(n => [n.id, periodSummary(n.resumenPeriodo)])))
const trends = computed(() => Object.fromEntries((data.value?.contenido ?? []).map(n => [n.id, notificationTrend(n.tendencia)])))
function exercise(n: Notification) {
  const signal = trends.value[n.id]
  return (locale.value === 'en' ? signal?.ejercicioEn : null) || signal?.ejercicio || signal?.musculo || ''
}
function category(n: Notification) {
  const signals = summaries.value[n.id]?.señales
  if (n.tipo === 'POSIBLE_ESTANCAMIENTO' || n.tipo === 'DESCENSO' || signals?.some(signal => signal.estado === 'DESCENSO')) return 'warning'
  if (n.tipo === 'PROGRESO' || signals?.some(signal => signal.estado === 'PROGRESO')) return 'positive'
  if (n.tipo === 'RECORDATORIO' || n.tipo === 'ADHERENCIA') return 'reminder'
  return 'neutral'
}
function message(n: Notification) {
  const signal = trends.value[n.id]
  if (signal && te(`notice.messages.${n.tipo}`)) {
    const text = t(`notice.messages.${n.tipo}`, { exercise: exercise(n) || t('notice.general') })
    return signal.usuario ? `${signal.usuario}, ${text}` : text
  }
  return n.inicioRachaRecuperacion ? t('recovery.message') : n.mensaje
}
let alive = true, sequence = 0
async function loadRecoveryPreference() {
  recoveryError.value = false
  try {
    const result = await getRecoveryPreference()
    if (alive && typeof result.activa === 'boolean') recovery.value = result.activa
  } catch { if (alive) recoveryError.value = true }
}
async function toggleRecovery() {
  if (recovery.value === undefined || recoverySaving.value) return
  recoverySaving.value = true
  recoveryError.value = false
  try {
    const result = await saveRecoveryPreference(!recovery.value)
    if (alive) recovery.value = result.activa
  } catch { if (alive) recoveryError.value = true }
  finally { if (alive) recoverySaving.value = false }
}
async function load() {
  const current = ++sequence; loading.value = true; error.value = false
  try { const value = await getNotifications(page.value); if (alive && sequence === current) data.value = value }
  catch { if (alive && sequence === current) error.value = true }
  finally { if (alive && sequence === current) loading.value = false }
}
async function read(id?: number) {
  saving.value = true; error.value = false
  try { if (id) await readNotification(id); else await readAllNotifications(); if (alive && data.value) data.value.contenido.forEach(n => { if (!id || n.id === id) n.leida = true }); await store.refresh() }
  catch { if (alive) error.value = true }
  finally { saving.value = false }
}
function turn(delta: number) { page.value += delta; void load() }
function noticeTitle(n: Notification) {
  return summaries.value[n.id] ? t('periodNotice.' + summaries.value[n.id]!.tipo)
    : n.inicioRachaRecuperacion ? t('recovery.title') : exercise(n) || n.titulo
}
function openNotice(n: Notification, event: MouseEvent) {
  (event.currentTarget as HTMLElement).parentElement?.querySelector('dialog')?.showModal()
  if (!n.leida) void read(n.id)
}
onMounted(() => {
  void load()
  void store.refresh()
  void loadRecoveryPreference()
}); onUnmounted(() => { alive = false; sequence++ })
</script>
<template>
  <AppLayout>
    <section class="dashboard-heading">
      <div><h1>{{ t('final.notifications') }}</h1><p>{{ t('final.notificationsIntro') }}</p></div><button v-if="store.count" class="secondary" :disabled="saving" @click="read()">
        {{ t('final.readAll') }}
      </button>
    </section>
    <section v-if="recovery !== undefined || recoveryError" class="flow-panel">
      <button
        v-if="recovery !== undefined" type="button" class="secondary recovery-preference" role="switch"
        :aria-checked="recovery" :disabled="recoverySaving" @click="toggleRecovery"
      >
        {{ t('recovery.preference') }} · {{ t(recovery ? 'recovery.enabled' : 'recovery.disabled') }}
      </button>
      <p v-if="recoveryError" role="alert">
        {{ t('recovery.preferenceError') }}
        <button v-if="recovery === undefined" type="button" class="text-button" @click="loadRecoveryPreference">
          {{ t('ex.retry') }}
        </button>
      </p>
    </section>
    <p v-if="error" role="alert" class="error">
      {{ t('flow.loadError') }} <button class="text-button" @click="load">
        {{ t('ex.retry') }}
      </button>
    </p><p v-if="loading" role="status">
      {{ t('ex.loading') }}
    </p>
    <template v-else-if="data">
      <p v-if="!data.total" class="flow-panel">
        {{ t('final.noNotifications') }}
      </p><ol v-else class="notification-list">
        <li v-for="n in data.contenido" :key="n.id" class="flow-panel notification-item" :class="[category(n), { unread: !n.leida }]">
          <button type="button" class="notice-card" aria-haspopup="dialog" :aria-controls="`notice-${n.id}`" @click="openNotice(n, $event)">
          <ExerciseIcon v-if="trends[n.id]?.codigo" class="notice-muscle" :code="automaticIcon([trends[n.id]!.codigo])" />
          <span v-else class="notification-symbol" aria-hidden="true">{{ category(n) === 'positive' ? '↗' : category(n) === 'warning' ? '↓' : category(n) === 'reminder' ? '◷' : 'ⓘ' }}</span><span>
            <span class="eyebrow">
              {{ te(`final.types.${n.tipo}`) ? t(`final.types.${n.tipo}`) : t('final.types.SISTEMA') }} · {{ t(n.leida ? 'final.read' : 'final.unread') }}
            </span>
            <strong>{{ noticeTitle(n) }}</strong>
            <time :datetime="n.fecha">{{ new Date(n.fecha).toLocaleString(locale) }}</time>
          </span>
          </button>
          <dialog :id="`notice-${n.id}`" class="finish-dialog" :aria-labelledby="`notice-title-${n.id}`">
            <header>
              <h2 :id="`notice-title-${n.id}`">{{ noticeTitle(n) }}</h2>
              <form method="dialog"><button type="submit" class="text-button" :aria-label="t('notice.close')">×</button></form>
            </header>
            <time :datetime="n.fecha">{{ new Date(n.fecha).toLocaleString(locale) }}</time>
            <template v-if="summaries[n.id]">
              <p v-if="summaries[n.id]!.usuario">{{ t('notice.greeting', { name: summaries[n.id]!.usuario }) }}</p>
              <p>{{ summaries[n.id]!.inicio }} – {{ summaries[n.id]!.fin }}</p>
              <p>{{ t('periodNotice.counts', { sesiones: summaries[n.id]!.sesiones, dias: summaries[n.id]!.dias, anteriores: summaries[n.id]!.anteriores }) }}</p>
              <p v-if="!summaries[n.id]!.señales.length">
                {{ t('trends.states.DATOS_INSUFICIENTES') }}
              </p>
              <ul v-else>
                <li v-for="signal in summaries[n.id]!.señales" :key="signal.id + ':' + signal.metrica">
                  <ExerciseIcon v-if="signal.musculo" class="notice-muscle" :code="automaticIcon([signal.musculo])" />
                  {{ locale === 'en' ? signal.nombreEn || signal.nombre : signal.nombre }}
                  · {{ signal.estado === 'DESCENSO' ? t('periodProgress.decrease') : t('trends.states.' + signal.estado) }}
                  · {{ t('periodProgress.' + (signal.metrica === 'REPETICIONES' && signal.referencia === 0 ? 'bodyweight' : signal.metrica), signal) }}
                </li>
              </ul>
            </template>
            <template v-else>
              <p>{{ message(n) }}</p>
              <template v-if="trends[n.id]">
                <p>{{ trends[n.id]!.inicio }} – {{ trends[n.id]!.fin }}</p>
                <p v-if="trends[n.id]!.codigo">
                  {{ te(`final.icons.${trends[n.id]!.codigo}`) ? t(`final.icons.${trends[n.id]!.codigo}`) : trends[n.id]!.musculo }}
                </p>
                <p v-if="trends[n.id]!.antes !== null && trends[n.id]!.despues !== null && ['CARGA', 'REPETICIONES'].includes(trends[n.id]!.metrica)">
                  {{ t(trends[n.id]!.metrica === 'CARGA' ? 'periodProgress.CARGA' : 'notice.repetitions', { antes: trends[n.id]!.antes, despues: trends[n.id]!.despues }) }}
                </p>
                <p v-if="trends[n.id]!.sesiones">
                  {{ t('notice.sessions', trends[n.id]!.sesiones!) }}
                </p>
              </template>
            </template>
            <div class="profile-actions">
              <button v-if="!n.leida" class="text-button" :disabled="saving" @click="read(n.id)">
                {{ t('final.markRead') }}
              </button>
              <form method="dialog"><button type="submit" class="secondary">{{ t('notice.close') }}</button></form>
            </div>
          </dialog>
        </li>
      </ol><nav v-if="data.total > 20" class="exercise-pagination" :aria-label="t('ex.pagination')">
        <button class="secondary" :disabled="page === 0" @click="turn(-1)">
          {{ t('ex.previous') }}
        </button><span>{{ page + 1 }}</span><button class="secondary" :disabled="(page + 1) * 20 >= data.total" @click="turn(1)">
          {{ t('ex.next') }}
        </button>
      </nav>
    </template>
  </AppLayout>
</template>

<style scoped>
.notification-item, .notification-item.unread {
  display: block;
  padding: 0;
  border: 2px solid var(--notice-color, #3776c5);
  background: color-mix(in srgb, var(--notice-color, #3776c5) 10%, var(--surface));
}
.notice-card {
  display: grid;
  grid-template-columns: 48px minmax(0, 1fr);
  align-items: start;
  gap: 1rem;
  width: 100%;
  padding: 1rem;
  text-align: start;
  color: inherit;
  background: transparent;
  border: 0;
  cursor: pointer;
}
.notice-card strong, .notice-card time { display: block; }
.notice-muscle { width: 48px; height: 48px; }
.positive { --notice-color: #18834d; }
.warning { --notice-color: #c14d57; }
</style>
