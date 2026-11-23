<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import AppLayout from '../layouts/AppLayout.vue'
import { getNotifications, refreshPeriodSummaries, periodSummary, getRecoveryPreference, saveRecoveryPreference, readNotification, readAllNotifications, type NotificationPage } from '../api/notifications'
import { useNotificationsStore } from '../stores/notifications'
const { t, te, locale } = useI18n(), store = useNotificationsStore()
const data = ref<NotificationPage>(), loading = ref(true), error = ref(false), saving = ref(false), page = ref(0)
const recovery = ref<boolean>(), recoverySaving = ref(false), recoveryError = ref(false)
const summaries = computed(() => Object.fromEntries((data.value?.contenido ?? []).map(n => [n.id, periodSummary(n.resumenPeriodo)])))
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
onMounted(() => {
  void refreshPeriodSummaries().catch(() => undefined).then(() => {
    if (alive) { void load(); void store.refresh() }
  })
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
        <li v-for="n in data.contenido" :key="n.id" class="flow-panel notification-item" :class="{ unread: !n.leida }">
          <span class="notification-symbol" aria-hidden="true">{{ ['PROGRESO', 'FRECUENCIA', 'ADHERENCIA'].includes(n.tipo) ? '↗' : n.tipo === 'RECORDATORIO' ? '◷' : 'ⓘ' }}</span><div>
            <p class="eyebrow">
              {{ te(`final.types.${n.tipo}`) ? t(`final.types.${n.tipo}`) : t('final.types.SISTEMA') }} · {{ t(n.leida ? 'final.read' : 'final.unread') }}
            </p>
            <template v-if="summaries[n.id]">
              <h2>{{ t('periodNotice.' + summaries[n.id]!.tipo) }}</h2>
              <p>{{ summaries[n.id]!.inicio }} – {{ summaries[n.id]!.fin }}</p>
              <p>{{ t('periodNotice.counts', { sesiones: summaries[n.id]!.sesiones, dias: summaries[n.id]!.dias, anteriores: summaries[n.id]!.anteriores }) }}</p>
              <p v-if="!summaries[n.id]!.señales.length">
                {{ t('trends.states.DATOS_INSUFICIENTES') }}
              </p>
              <ul v-else>
                <li v-for="signal in summaries[n.id]!.señales" :key="signal.id + ':' + signal.metrica">
                  {{ locale === 'en' ? signal.nombreEn || signal.nombre : signal.nombre }}
                  · {{ signal.estado === 'DESCENSO' ? t('periodProgress.decrease') : t('trends.states.' + signal.estado) }}
                  · {{ t('periodProgress.' + (signal.metrica === 'REPETICIONES' && signal.referencia === 0 ? 'bodyweight' : signal.metrica), signal) }}
                </li>
              </ul>
            </template>
            <template v-else>
              <h2>{{ n.inicioRachaRecuperacion ? t('recovery.title') : n.titulo }}</h2>
              <p>{{ n.inicioRachaRecuperacion ? t('recovery.message') : n.mensaje }}</p>
            </template>
            <time :datetime="n.fecha">{{ new Date(n.fecha).toLocaleString(locale) }}</time><div class="profile-actions">
              <button v-if="!n.leida" class="text-button" :disabled="saving" @click="read(n.id)">
                {{ t('final.markRead') }}
              </button><RouterLink v-if="n.contexto === '/app/progreso'" to="/app/progreso">{{ t('final.openContext') }}</RouterLink>
            </div>
          </div>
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
