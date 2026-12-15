<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import AppLayout from '../layouts/AppLayout.vue'
import MetricChart from '../components/MetricChart.vue'
import MuscleGroups from '../components/MuscleGroups.vue'
import ProgressExtras from '../components/ProgressExtras.vue'
import ProgressMuscleMap from '../components/ProgressMuscleMap.vue'
import ProgressSession from '../components/ProgressSession.vue'
import ExerciseIcon from '../components/ExerciseIcon.vue'
import HistoricalExerciseComparison from '../components/HistoricalExerciseComparison.vue'
import { automaticIcon } from '../types/exercise-icons'
import { getProfile } from '../api/profile'
import { getOlderWorkouts, getProgressDashboard, getProgressObservations, getTrends, summaryPath,
  type DashboardExercise, type DashboardPeriod, type DashboardSignal, type ProgressDashboard } from '../api/training'

const { t, te, locale } = useI18n()
const periods: DashboardPeriod[] = ['DIA', 'SEMANA', 'MES', 'HISTORICO']
const period = ref<DashboardPeriod>('DIA'), selectedDate = ref(''), today = ref('')
const historic = computed(() => period.value === 'HISTORICO')
const data = ref<ProgressDashboard>(), loading = ref(false), failed = ref(false), retry = ref(0)
const comparisonMonth = ref(''), comparison = ref<ProgressDashboard['comparacion']>()
const comparisonFailed = ref(false), comparisonLoading = ref(false)
const group = ref(''), exercise = ref(0), resultExercise = ref(0)
const profileWeight = ref<number | null>(null), weightFailed = ref(false)
const workoutsShown = ref(5), older = ref(false), historyBusy = ref(false), historyError = ref(false)
const requestDate = computed(() => historic.value ? '' : selectedDate.value)

watch([period, requestDate, retry], async ([scope, date], _, cleanup) => {
  let active = true
  cleanup(() => { active = false })
  data.value = undefined
  comparisonMonth.value = ''
  comparison.value = undefined
  workoutsShown.value = 5
  historyError.value = false
  historyBusy.value = false
  loading.value = true
  failed.value = false
  try {
    const result = await getProgressDashboard(scope, date)
    if (!active) return
    data.value = result
    today.value = result.hoy
    older.value = result.historial?.length === 30
    if (scope === 'HISTORICO' && !result.pesoCorporal?.length) {
      weightFailed.value = false
      void getProfile().then(profile => { if (active) profileWeight.value = profile.pesoKg })
        .catch(() => { if (active) weightFailed.value = true })
    }
  } catch { if (active) failed.value = true }
  finally { if (active) loading.value = false }
}, { immediate: true })

watch(comparisonMonth, async (month, _, cleanup) => {
  let active = true
  cleanup(() => { active = false })
  comparison.value = undefined
  comparisonLoading.value = Boolean(month)
  comparisonFailed.value = false
  if (!month) return
  try {
    const result = await getProgressDashboard('HISTORICO', month + '-01')
    if (active) comparison.value = result.comparacion
  } catch { if (active) comparisonFailed.value = true }
  finally { if (active) comparisonLoading.value = false }
})

async function moreWorkouts() {
  const dashboard = data.value
  const last = dashboard?.historial?.at(-1)
  if (!dashboard || !last || historyBusy.value) return
  workoutsShown.value += 5
  if (!older.value || workoutsShown.value < dashboard.historial!.length) return
  historyBusy.value = true
  historyError.value = false
  try {
    const page = await getOlderWorkouts(last.id)
    if (dashboard === data.value) {
      dashboard.historial!.push(...page.historial)
      older.value = page.historial.length === 30
    }
  } catch { if (dashboard === data.value) historyError.value = true }
  finally { if (dashboard === data.value) historyBusy.value = false }
}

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
const name = (item: DashboardExercise) => locale.value === 'en' ? item.nombreEn || item.nombre : item.nombre
const codes = (item: DashboardExercise) => item.codigosGrupos?.split(',').filter(Boolean) ?? []
const muscles = computed(() => data.value?.musculos ?? [])
const muscleLabel = (item: { codigo: string; nombre: string }) => te('ex.options.' + item.codigo) ? t('ex.options.' + item.codigo) : item.nombre
const muscleUsesSets = computed(() => muscles.value.every(item => item.series != null))
const exercises = computed(() => data.value?.ejercicios ?? [])
const filteredExercises = computed(() => exercises.value.filter(item => !group.value || codes(item).includes(group.value)))
const records = computed(() => exercises.value.filter(item => (item.mejorCarga ?? 0) > 0))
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
  ['exercises', stats.value.ejerciciosRealizados == null ? '—' : number(stats.value.ejerciciosRealizados)],
] : [])
const activeComparison = computed(() => comparisonMonth.value ? comparison.value : data.value?.comparacion)
const signals = (id: number) => activeComparison.value?.ejercicios.filter(item => item.id === id && item.metrica) ?? []
function evidence(signal: DashboardSignal) {
  return t(signal.metrica === 'CARGA' ? 'dashboardProgress.compareLoad'
    : signal.referencia === 0 ? 'dashboardProgress.compareBodyweight' : 'dashboardProgress.compareReps',
  { before: number(signal.antes!), after: number(signal.despues!), reference: number(signal.referencia!) })
}
const observations = ref<Awaited<ReturnType<typeof getProgressObservations>>>()
const result = ref<Awaited<ReturnType<typeof getProgressObservations>>>()
const observationsFailed = ref(false), resultsFailed = ref(false)
const trends = ref<Awaited<ReturnType<typeof getTrends>>>([])
const resultTrends = ref<Awaited<ReturnType<typeof getTrends>>>([])
watch(group, () => { resultExercise.value = 0 })
watch(historic, () => { group.value = ''; exercise.value = 0; resultExercise.value = 0 })
watch(exercise, async (id, _, cleanup) => {
  let active = true
  cleanup(() => { active = false })
  observations.value = undefined
  observationsFailed.value = false
  trends.value = []
  if (!id) return
  try {
    const response = await getProgressObservations('HISTORICO', '', id)
    if (active) observations.value = response
  } catch { if (active) observationsFailed.value = true }
  try {
    const saved = await getTrends()
    if (active) trends.value = saved.filter(item => item.ejercicio === id)
  } catch { /* Recorded observations remain available. */ }
})
watch(resultExercise, async (id, _, cleanup) => {
  let active = true
  cleanup(() => { active = false })
  result.value = undefined
  resultTrends.value = []
  resultsFailed.value = false
  if (!id) return
  void getTrends().then(saved => {
    if (active) resultTrends.value = saved.filter(item => item.ejercicio === id)
  }).catch(() => { /* The historical comparison remains available. */ })
  try {
    const response = await getProgressObservations('HISTORICO', '', id)
    if (active) result.value = response
  } catch { if (active) resultsFailed.value = true }
})
const chartMetrics = [
  { field: 'carga', title: 'maxLoad', unit: 'kg' },
  { field: 'repeticiones', title: 'maxReps', unit: 'reps' },
  { field: 'series', title: 'sets', unit: 'sets' },
  { field: 'volumen', title: 'loadVolume', unit: 'kg·rep' },
] as const
const exerciseCharts = computed(() => chartMetrics.map(metric => {
  const points = observations.value?.evolucion.filter(point => point[metric.field] != null) ?? []
  return { ...metric, points }
}).filter(metric => metric.points.length))
const groupVolume = computed(() => data.value?.evolucionMuscular?.filter(item => item.codigo === group.value && item.volumen != null) ?? [])
const weight = computed(() => data.value?.pesoCorporal ?? [])
const latestWeight = computed(() => weight.value.at(-1)?.peso ?? profileWeight.value)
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
          <section class="flow-panel">
            <h2>{{ t('dashboardProgress.comparison') }}</h2>
            <label>{{ t('dashboardProgress.comparisonMonth') }}
              <input type="month" :max="today.slice(0, 7)" :value="comparisonMonth || activeComparison?.reciente.inicio.slice(0, 7)"
                @change="comparisonMonth = ($event.target as HTMLInputElement).value">
            </label>
            <p v-if="comparisonFailed" role="alert">{{ t('flow.loadError') }}</p>
            <p v-else-if="comparisonLoading" role="status">{{ t('ex.loading') }}</p>
            <MetricChart v-else-if="activeComparison && (activeComparison.anterior.sesiones || activeComparison.reciente.sesiones)"
              type="bar" :title="t('dashboardProgress.comparison')" :unit="t('dashboardProgress.sessions')"
              :labels="[activeComparison.anterior, activeComparison.reciente].map(p => dateLabel(p.inicio) + ' – ' + dateLabel(p.fin))"
              :values="[activeComparison.anterior.sesiones, activeComparison.reciente.sesiones]" />
            <p v-else>{{ t('dashboardProgress.noComparison') }}</p>
          </section>

          <section class="flow-panel">
            <h2>{{ t('dashboardProgress.results') }}</h2>
            <label>{{ t('analysisHub.groupLabel') }}
              <select v-model="group">
                <option value="">{{ t('analysisHub.allGroups') }}</option>
                <option v-for="muscle in muscles" :key="muscle.codigo" :value="muscle.codigo">{{ muscleLabel(muscle) }}</option>
              </select>
            </label>
            <p v-if="!filteredExercises.length">{{ t('analysisHub.empty') }}</p>
            <article v-for="item in filteredExercises" :key="item.id" class="result">
              <button class="text-button result-button" type="button" :aria-expanded="resultExercise === item.id"
                @click="resultExercise = resultExercise === item.id ? 0 : item.id">
                <ExerciseIcon :code="automaticIcon(codes(item))" aria-hidden="true" />{{ name(item) }}
              </button>
              <template v-if="resultExercise === item.id">
                <HistoricalExerciseComparison v-if="result?.comparacionHistorica"
                  :comparison="result.comparacionHistorica" :exercise="name(item)"
                  :groups="muscles.filter(muscle => codes(item).includes(muscle.codigo)).map(muscleLabel)" />
                <div v-if="resultTrends.length">
                  <h3>{{ t('historicExercise.trend') }}</h3>
                  <p v-for="trend in resultTrends" :key="trend.id">
                    {{ t('trends.metrics.' + trend.metrica) }} · {{ t('trends.states.' + trend.estado) }}
                    · {{ dateLabel(trend.inicio) }} – {{ dateLabel(trend.fin) }}
                  </p>
                </div>
                <h3 v-if="signals(item.id).length">{{ t('dashboardProgress.comparisonMonth') }}</h3>
                <p v-for="signal in signals(item.id)" :key="signal.metrica">{{ t('dashboardProgress.states.' + signal.estado) }} · {{ evidence(signal) }}</p>
                <p v-if="resultsFailed" role="alert">{{ t('flow.loadError') }}</p>
                <p v-else-if="!result" role="status">{{ t('ex.loading') }}</p>
                <ProgressSession v-for="entry in result?.sesionesDetalle" :key="entry.id" :entry="entry" :date="dateLabel(entry.fecha)" :exercise="item.id" />
              </template>
            </article>
          </section>

          <section class="flow-panel">
            <h2>{{ t('analysisHub.map') }}</h2><ProgressMuscleMap v-model="group" :activity="muscles" />
            <MetricChart v-if="groupVolume.length" caption type="line" :title="t('dashboardProgress.loadVolume')" unit="kg·rep"
              :labels="groupVolume.map(p => dateLabel(p.fecha))" :values="groupVolume.map(p => p.volumen!)" />
          </section>

          <section class="flow-panel">
            <h2>{{ t('dashboardProgress.exerciseHistory') }}</h2>
            <label for="load-exercise">{{ t('flow.exercises') }}</label>
            <select id="load-exercise" v-model.number="exercise">
              <option :value="0">{{ t('round.chooseHistoryExercise') }}</option>
              <option v-for="item in exercises" :key="item.id" :value="item.id">{{ name(item) }}</option>
            </select>
            <p v-if="observationsFailed" role="alert">{{ t('flow.loadError') }}</p>
            <p v-else-if="exercise && !observations" role="status">{{ t('ex.loading') }}</p>
            <p v-else-if="exercise && !exerciseCharts.length">{{ t('analysisHub.empty') }}</p>
            <div v-else-if="exerciseCharts.length" class="progress-charts">
              <MetricChart v-for="metric in exerciseCharts" :key="metric.field" caption type="line"
                :title="t('dashboardProgress.' + metric.title)" :unit="['kg', 'kg·rep'].includes(metric.unit) ? metric.unit : t('dashboardProgress.' + metric.unit)"
                :labels="metric.points.map(p => dateLabel(p.fecha))" :values="metric.points.map(p => p[metric.field]!)" />
            </div>
            <div v-if="trends.length">
              <h3>{{ t('trends.title') }}</h3>
              <p v-for="trend in trends" :key="trend.id">
                {{ t('trends.metrics.' + trend.metrica) }} · {{ t('trends.states.' + trend.estado) }} · {{ dateLabel(trend.inicio) }} – {{ dateLabel(trend.fin) }}
              </p>
            </div>
          </section>

          <section class="flow-panel">
            <h2>{{ t('dashboardProgress.bodyWeight') }}</h2>
            <p v-if="weightFailed" role="alert">{{ t('flow.loadError') }}</p>
            <p v-else-if="latestWeight != null">{{ t('analysisHub.latestWeight', { weight: number(latestWeight) }) }}</p>
            <MetricChart v-if="weight.length >= 2" type="line" :title="t('dashboardProgress.bodyWeight')" unit="kg"
              :labels="weight.map(p => dateLabel(p.fecha))" :values="weight.map(p => p.peso)" />
            <p v-else-if="!weightFailed">{{ t('analysisHub.noWeightHistory') }}</p>
          </section>
          <ProgressExtras />
          <section class="flow-panel">
            <h2>{{ t('analysisHub.records') }}</h2>
            <p v-if="!records.length">{{ t('analysisHub.empty') }}</p>
            <ul v-else class="records">
              <li v-for="item in records" :key="item.id">
                <ExerciseIcon :code="automaticIcon(codes(item))" aria-hidden="true" />
                {{ t('analysisHub.record', { name: name(item) }) }} — {{ number(item.mejorCarga!) }} kg
              </li>
            </ul>
          </section>

          <details v-if="data.historial?.length" class="flow-panel">
            <summary>{{ t('flow.history') }}</summary>
            <ol id="recent-workouts" class="history-list">
              <li v-for="workout in data.historial.slice(0, workoutsShown)" :key="workout.id">
                <div><RouterLink :to="summaryPath(workout)">{{ workout.nombre }}</RouterLink><p>{{ dateLabel(workout.fecha) }} · {{ t('flow.states.' + workout.estado) }}</p></div>
                <p v-if="workout.duracion != null">{{ duration(workout.duracion) }}</p>
              </li>
            </ol>
            <p v-if="historyError" role="alert">{{ t('flow.loadError') }}</p>
            <div class="profile-actions">
              <button v-if="workoutsShown < data.historial.length || older" class="secondary" :disabled="historyBusy" aria-controls="recent-workouts"
                @click="moreWorkouts">{{ t(historyBusy ? 'ex.loading' : 'dashboardProgress.moreWorkouts') }}</button>
              <button v-if="workoutsShown > 5 && data.historial.length > 5" class="text-button" aria-controls="recent-workouts"
                @click="workoutsShown = 5">{{ t('dashboardProgress.fewerWorkouts') }}</button>
            </div>
          </details>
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
