<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import AppLayout from '../layouts/AppLayout.vue'
import MetricChart from '../components/MetricChart.vue'
import MuscleGroups from '../components/MuscleGroups.vue'
import ProgressExtras from '../components/ProgressExtras.vue'
import ProgressSession from '../components/ProgressSession.vue'
import HistoricalProgress from '../components/HistoricalProgress.vue'
import { getProgressDashboard, type DashboardPeriod, type ProgressDashboard } from '../api/training'

const { t, te, locale } = useI18n()
const periods: DashboardPeriod[] = ['DIA', 'SEMANA', 'MES', 'HISTORICO']
const period = ref<DashboardPeriod>('DIA'), selectedDate = ref(''), today = ref('')
const historic = computed(() => period.value === 'HISTORICO')
const data = ref<ProgressDashboard>(), loading = ref(false), failed = ref(false), retry = ref(0)
const requestDate = computed(() => historic.value ? '' : selectedDate.value)

watch([period, requestDate, retry], async ([scope, date], _, cleanup) => {
  let active = true
  cleanup(() => { active = false })
  data.value = undefined
  loading.value = true
  failed.value = false
  try {
    const result = await getProgressDashboard(scope, date)
    if (!active) return
    data.value = result
    today.value = result.hoy
  } catch { if (active) failed.value = true }
  finally { if (active) loading.value = false }
}, { immediate: true })

function dateLabel(date: string | number | null, options: Intl.DateTimeFormatOptions = { dateStyle: 'medium' }) {
  const day = typeof date === 'string' ? date.match(/^\d{4}-\d{2}-\d{2}/)?.[0] : undefined
  const value = new Date(day ? day + 'T00:00:00Z' : typeof date === 'number' ? date : '')
  return Number.isNaN(value.getTime()) ? '—' : new Intl.DateTimeFormat(locale.value, { ...options, timeZone: 'UTC' }).format(value)
}
const number = (value: number) => value.toLocaleString(locale.value, { maximumFractionDigits: 2 })
function duration(seconds: number | null) {
  if (seconds == null) return '—'
  const minutes = Math.floor(seconds / 60)
  if (!minutes) return t('analysisHub.seconds', { value: seconds })
  const hours = Math.floor(minutes / 60), remainder = minutes % 60
  return hours ? t('analysisHub.duration', { hours, minutes: remainder }) : t('dashboardProgress.minutes', { value: minutes })
}
const muscles = computed(() => data.value?.musculos ?? [])
const muscleLabel = (item: { codigo: string; nombre: string }) => te('ex.options.' + item.codigo) ? t('ex.options.' + item.codigo) : item.nombre
const muscleUsesSets = computed(() => muscles.value.every(item => item.series != null))
const monthly = computed(() => {
  const points = data.value?.actividad ?? []
  if (!points.length) return []
  const counts = new Map(points.map(point => [point.fecha, point.sesiones]))
  const cursor = new Date(points[0].fecha + 'T00:00:00Z')
  const last = data.value!.hoy.slice(0, 7)
  const months = []
  while (cursor.toISOString().slice(0, 7) <= last) {
    const date = cursor.toISOString().slice(0, 10)
    months.push({ date, sessions: counts.get(date) ?? 0 })
    cursor.setUTCMonth(cursor.getUTCMonth() + 1)
  }
  return months
})
const monthLabels = computed(() => monthly.value.map(point => dateLabel(point.date, { month: 'short', year: 'numeric' })))
const accumulated = computed(() => { let total = 0; return monthly.value.map(point => total += point.sessions) })
const stats = computed(() => data.value?.totales)
const indicators = computed(() => stats.value ? [
  ['first', dateLabel(stats.value.primera)],
  ['sessions', number(stats.value.sesiones)],
  ['days', number(stats.value.dias)],
  ['time', duration(stats.value.segundos)],
] : [])
</script>

<template>
  <AppLayout>
    <div class="progress-page">
      <h1>{{ t('flow.progress') }}</h1>
      <div class="flow-panel progress-controls">
        <div class="period-picker" role="group" :aria-label="t('dashboardProgress.period')">
          <button v-for="option in periods" :key="option" type="button" :class="period === option ? 'primary' : 'secondary'"
            :aria-pressed="period === option" @click="period = option">{{ t('dashboardProgress.periods.' + option) }}</button>
        </div>
        <label v-if="!historic">
          {{ t('dashboardProgress.date.' + period) }}
          <input :type="period === 'MES' ? 'month' : 'date'" :max="period === 'MES' ? today.slice(0, 7) : today"
            :value="period === 'MES' ? (selectedDate || today).slice(0, 7) : selectedDate || today"
            @change="selectedDate = ($event.target as HTMLInputElement).value.length === 7 ? ($event.target as HTMLInputElement).value + '-01' : ($event.target as HTMLInputElement).value">
        </label>
      </div>
      <p v-if="loading" role="status">{{ t('ex.loading') }}</p>
      <p v-else-if="failed" role="alert">{{ t('flow.loadError') }} <button class="text-button" @click="retry++">{{ t('ex.retry') }}</button></p>
      <template v-else-if="data && stats">
        <template v-if="!historic">
          <p>{{ dateLabel(data.inicio) }}<template v-if="data.fin !== data.inicio"> – {{ dateLabel(data.fin) }}</template></p>
          <p v-if="!stats.sesiones" class="flow-panel">{{ t(period === 'DIA' ? 'dashboardProgress.emptyDay' : 'dashboardProgress.emptyPeriod') }}</p>
          <template v-else>
            <section class="flow-panel"><h2>{{ t('dashboardProgress.time') }}</h2><strong>{{ duration(stats.segundos) }}</strong></section>
            <section v-if="muscles.length" class="flow-panel">
              <h2>{{ t('analysisHub.trainedMuscles') }}</h2><MuscleGroups :groups="muscles" />
            </section>
            <section v-if="data.sesiones?.length" class="flow-panel">
              <h2>{{ t('dashboardProgress.exercises') }}</h2>
              <ProgressSession v-for="entry in data.sesiones" :key="entry.id + ':' + period" :entry="entry"
                :date="dateLabel(entry.fecha)" :expanded="period === 'DIA'" />
            </section>
          </template>
        </template>
        <template v-else>
          <div class="progress-metrics">
            <article v-for="[label, value] in indicators" :key="label" class="flow-panel">
              <h2>{{ t('dashboardProgress.' + label) }}</h2><strong>{{ value }}</strong>
            </article>
          </div>
          <p v-if="!stats.sesiones" class="flow-panel">{{ t('flow.noHistory') }}</p>
          <div class="progress-charts">
            <section class="flow-panel">
              <h2>{{ t('dashboardProgress.activity.HISTORICO') }}</h2>
              <MetricChart v-if="monthly.length" type="bar" :title="t('dashboardProgress.activity.HISTORICO')"
                :unit="t('dashboardProgress.sessions')" :labels="monthLabels" :values="monthly.map(point => point.sessions)" />
              <p v-else>{{ t('analysisHub.empty') }}</p>
            </section>
            <section class="flow-panel">
              <h2>{{ t('dashboardProgress.timeline') }}</h2>
              <MetricChart v-if="monthly.length" type="line" :title="t('dashboardProgress.timeline')"
                :unit="t('dashboardProgress.sessions')" :labels="monthLabels" :values="accumulated" />
              <p v-else>{{ t('analysisHub.empty') }}</p>
            </section>
          </div>
        </template>

        <section v-if="historic || muscles.length" class="flow-panel">
          <h2>{{ t('analysisHub.distribution') }}</h2>
          <MetricChart v-if="muscles.length" type="doughnut" :title="t('analysisHub.distribution')"
            :unit="t(muscleUsesSets ? 'dashboardProgress.sets' : 'dashboardProgress.exercises')"
            :labels="muscles.map(muscleLabel)" :values="muscles.map(item => muscleUsesSets ? item.series! : item.realizados)" />
          <p v-else>{{ t('analysisHub.empty') }}</p>
        </section>

        <template v-if="historic">
          <HistoricalProgress :dashboard="data" />
          <ProgressExtras />
        </template>
      </template>
    </div>
  </AppLayout>
</template>

<style scoped>
.progress-page { display: grid; gap: 1rem; }
.progress-page h1, .progress-page .flow-panel > h2:first-child { margin-top: 0; }
.progress-page .flow-panel { margin: 0; min-width: 0; }
.progress-controls, .period-picker { display: flex; align-items: end; flex-wrap: wrap; gap: .5rem; }
.progress-controls { justify-content: space-between; }
.progress-controls label { display: grid; gap: .35rem; }
.period-picker button { min-height: 44px; }
.progress-metrics, .progress-charts { display: grid; gap: .75rem; }
.progress-metrics { grid-template-columns: repeat(auto-fit, minmax(min(100%, 9rem), 1fr)); }
.progress-charts { grid-template-columns: repeat(auto-fit, minmax(min(100%, 19rem), 1fr)); }
.progress-metrics h2 { font-size: .9rem; color: var(--muted); }
.progress-metrics strong { font-size: 1.35rem; color: var(--accent); }
.progress-page :deep(figure) { min-width: 0; margin-inline: 0; }
.result { border-bottom: 1px solid var(--line); padding-block: .5rem; }
.result-button, .records li { display: flex; align-items: center; gap: .55rem; }
.result-button .exercise-icon, .records .exercise-icon { width: 2.5rem; height: 2.5rem; flex: none; color: var(--accent); }
.records { padding: 0; list-style: none; }
.records li + li { margin-top: .45rem; }
summary { cursor: pointer; font-weight: 650; }
</style>
