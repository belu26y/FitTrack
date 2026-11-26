<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import MetricChart from '../components/MetricChart.vue'
import AppLayout from '../layouts/AppLayout.vue'
import { getOlderWorkouts, getProgressDashboard, getProgressObservations, summaryPath, type DashboardPeriod, type DashboardSignal, type ProgressDashboard, type ProgressObservation } from '../api/training'

const { t, te, locale } = useI18n()
const periods: DashboardPeriod[] = ['DIA', 'SEMANA', 'MES', 'HISTORICO']
const period = ref<DashboardPeriod>('DIA'), selectedDate = ref(''), today = ref('')
const data = ref<ProgressDashboard>(), loading = ref(false), error = ref(false)
const exercise = ref(0), observations = ref<ProgressObservation[]>([]), observing = ref(false), observationError = ref(false)
const reload = ref(0)
const comparisonMonth = ref('')
const historyBusy = ref(false), historyError = ref(false), hasOlderWorkouts = ref(false)
const historyStep = 5
const visibleWorkouts = ref(historyStep)
const requestDate = computed(() => period.value === 'HISTORICO' ? comparisonMonth.value : selectedDate.value)

watch([period, requestDate, reload], async ([scope, date], _, cleanup) => {
  let active = true
  cleanup(() => { active = false })
  loading.value = true
  error.value = false
  data.value = undefined
  exercise.value = 0
  historyBusy.value = false
  historyError.value = false
  visibleWorkouts.value = historyStep
  try {
    const dashboard = await getProgressDashboard(scope, date)
    if (active) {
      data.value = dashboard
      today.value = dashboard.hoy
      hasOlderWorkouts.value = dashboard.historial?.length === 30
    }
  } catch { if (active) error.value = true }
  finally { if (active) loading.value = false }
}, { immediate: true })

async function loadOlderWorkouts() {
  const dashboard = data.value
  const last = dashboard?.historial?.at(-1)
  if (!dashboard || !last || historyBusy.value) return
  historyBusy.value = true
  historyError.value = false
  try {
    const { historial } = await getOlderWorkouts(last.id)
    if (data.value === dashboard) {
      dashboard.historial!.push(...historial)
      hasOlderWorkouts.value = historial.length === 30
    }
  } catch { if (data.value === dashboard) historyError.value = true }
  finally { if (data.value === dashboard) historyBusy.value = false }
}

async function showMoreWorkouts() {
  const loaded = data.value?.historial?.length ?? 0
  if (historyBusy.value) return
  if (visibleWorkouts.value <= loaded) visibleWorkouts.value += historyStep
  if (hasOlderWorkouts.value && visibleWorkouts.value >= loaded) {
    await loadOlderWorkouts()
  }
}

watch([exercise, data], async ([id, dashboard], _, cleanup) => {
  let active = true
  cleanup(() => { active = false })
  observations.value = []
  observationError.value = false
  observing.value = !!id && !!dashboard
  if (!id || !dashboard) return
  try {
    const result = await getProgressObservations(period.value, requestDate.value, id)
    if (active) observations.value = result.evolucion
  } catch { if (active) observationError.value = true }
  finally { if (active) observing.value = false }
})

function pickDate(event: Event) {
  const value = (event.target as HTMLInputElement).value
  selectedDate.value = value.length === 7 ? value + '-01' : value
}
function dateLabel(date: string, options: Intl.DateTimeFormatOptions = { dateStyle: 'medium' }) {
  return new Intl.DateTimeFormat(locale.value, { ...options, timeZone: 'UTC' }).format(new Date(date + 'T00:00:00Z'))
}
const number = (value: number) => Number(value).toLocaleString(locale.value, { maximumFractionDigits: 2 })
const name = (item: { nombre: string; nombreEn?: string }) => locale.value === 'en' ? item.nombreEn || item.nombre : item.nombre
const muscle = (item: { codigo: string; nombre: string }) => te('ex.options.' + item.codigo) ? t('ex.options.' + item.codigo) : item.nombre
const signals = computed(() => data.value?.comparacion?.ejercicios ?? [])
const improvements = computed(() => signals.value.filter(s => s.estado === 'PROGRESO'))
const comparedSignals = computed(() => period.value === 'SEMANA' ? improvements.value : signals.value)
const activity = computed(() => {
  const values = data.value?.actividad ?? []
  if (period.value !== 'SEMANA' || !data.value) return values
  const byDate = new Map(values.map(v => [v.fecha, v]))
  const cursor = new Date(data.value.inicio + 'T00:00:00Z')
  const days = []
  while (cursor.toISOString().slice(0, 10) <= data.value.fin) {
    const date = cursor.toISOString().slice(0, 10)
    days.push(byDate.get(date) ?? { fecha: date, sesiones: 0, dias: 0 })
    cursor.setUTCDate(cursor.getUTCDate() + 1)
  }
  return days
})
const activityLabels = computed(() => activity.value.map(p => period.value === 'HISTORICO'
  ? dateLabel(p.fecha, { month: 'short', year: 'numeric' }) : dateLabel(p.fecha, { weekday: 'short', day: 'numeric', month: 'short' })))
const activityTitle = computed(() => t('dashboardProgress.activity.' + period.value))
const cumulative = computed(() => {
  let sessions = 0
  return activity.value.map(point => sessions += point.sesiones)
})
const loadPoints = computed(() => observations.value.filter(p => p.carga !== null))
const repPoints = computed(() => observations.value.filter(p => p.repeticiones !== null))
const metrics = computed(() => {
  const stats = data.value?.totales
  if (!stats) return []
  const count = (key: string, value: number | null) => ({ label: t('dashboardProgress.' + key), value: value === null ? '—' : number(value) })
  const time = { label: t('dashboardProgress.time'), value: stats.segundos === null ? '—' : t('dashboardProgress.minutes', { value: number(Math.round(stats.segundos / 60)) }) }
  const reps = count('reps', stats.repeticiones)
  const exercises = count('exercises', stats.ejercicios)
  const sessions = count('sessions', stats.sesiones)
  const days = count('days', stats.dias)
  const sets = count('sets', stats.series)
  const load = { label: t('dashboardProgress.loadVolume'), value: stats.volumen === null ? '—' : number(stats.volumen) + ' kg·rep' }
  if (period.value === 'DIA') return [time, exercises, sets, reps]
  if (period.value === 'SEMANA') return [days, sessions, time, exercises, reps, load]
  if (period.value === 'MES') return [days, sessions, time, sets, reps, load]
  return [{ label: t('dashboardProgress.first'), value: stats.primera ? dateLabel(stats.primera) : '—' }, sessions, days, time, exercises, reps]
})
function evidence(signal: DashboardSignal) {
  const before = number(signal.antes!), after = number(signal.despues!), reference = number(signal.referencia!)
  return t(signal.metrica === 'CARGA' ? 'dashboardProgress.compareLoad' :
    signal.referencia === 0 ? 'dashboardProgress.compareBodyweight' : 'dashboardProgress.compareReps', { before, after, reference })
}
</script>

<template>
  <AppLayout>
    <div class="progress-page">
      <header>
        <h1>{{ t('flow.progress') }}</h1>
      </header>
      <div class="progress-controls flow-panel">
        <div class="period-picker" role="group" :aria-label="t('dashboardProgress.period')">
          <button v-for="option in periods" :key="option" type="button" :class="period === option ? 'primary' : 'secondary'" :aria-pressed="period === option" @click="period = option">
            {{ t('dashboardProgress.periods.' + option) }}
          </button>
        </div>
        <label v-if="period !== 'HISTORICO'" class="date-picker">
          {{ t('dashboardProgress.date.' + period) }}
          <input
            :type="period === 'MES' ? 'month' : 'date'"
            :value="period === 'MES' ? (selectedDate || today).slice(0, 7) : selectedDate || today"
            :max="period === 'MES' ? today.slice(0, 7) : today"
            @change="pickDate"
          >
        </label>
        <label v-else class="date-picker">
          {{ t('dashboardProgress.comparisonMonth') }}
          <input
            type="month" :value="(comparisonMonth || data?.comparacion?.reciente.inicio || '').slice(0, 7)" :max="today.slice(0, 7)"
            @change="comparisonMonth = ($event.target as HTMLInputElement).value ? ($event.target as HTMLInputElement).value + '-01' : ''"
          >
        </label>
      </div>
      <p v-if="loading" role="status">
        {{ t('ex.loading') }}
      </p>
      <p v-else-if="error" class="error" role="alert">
        {{ t('flow.loadError') }} <button type="button" class="text-button" @click="reload++">
          {{ t('ex.retry') }}
        </button>
      </p>
      <template v-else-if="data">
        <p v-if="period !== 'HISTORICO'" class="period-range">
          {{ dateLabel(data.inicio) }}<template v-if="data.inicio !== data.fin">
            – {{ dateLabel(data.fin) }}
          </template>
        </p>
        <section v-if="!data.totales.sesiones" class="flow-panel">
          <p>{{ t(period === 'DIA' ? 'dashboardProgress.emptyDay' : period === 'HISTORICO' ? 'flow.noHistory' : 'dashboardProgress.emptyPeriod') }}</p>
          <RouterLink v-if="period === 'DIA' && data.inicio === data.hoy" class="text-button" to="/app/entrenar">{{ t('flow.train') }}</RouterLink>
        </section>
        <template v-else>
          <div class="progress-metrics">
            <article v-for="item in metrics" :key="item.label" class="flow-panel">
              <h2>{{ item.label }}</h2>
              <strong>{{ item.value }}</strong>
            </article>
          </div>

          <template v-if="period === 'DIA'">
            <section v-for="session in data.sesiones" :key="session.id" class="flow-panel">
              <h2><RouterLink :to="summaryPath(session)">{{ session.nombre }}</RouterLink></h2>
              <p>{{ dateLabel(session.fecha) }}<span v-if="session.duracion !== null"> · {{ t('dashboardProgress.minutes', { value: Math.round(session.duracion / 60) }) }}</span></p>
              <ul class="recorded-exercises">
                <li v-for="row in data.ejerciciosDia?.filter(e => e.sesion === session.id)" :key="row.id">
                  <strong>{{ name(row) }}</strong>
                  <span>{{ t('dashboardProgress.exerciseRecord', { sets: row.series, reps: row.repeticiones ?? '—' }) }}</span>
                  <span v-if="row.carga !== null">{{ t('dashboardProgress.maxLoad') }} · {{ number(row.carga) }} kg</span>
                  <span v-if="row.asistencia !== null">{{ t('dashboardProgress.assistance') }} · {{ number(row.asistencia) }} kg</span>
                  <p v-if="!data.cambiosDia?.some(s => s.sesion === session.id && s.id === row.idEjercicio)">
                    {{ t('dashboardProgress.insufficient') }}
                  </p>
                  <p v-for="signal in data.cambiosDia?.filter(s => s.sesion === session.id && s.id === row.idEjercicio)" :key="signal.metrica">
                    {{ t('dashboardProgress.states.' + signal.estado) }} · {{ evidence(signal) }}<span v-if="signal.fecha"> · {{ dateLabel(signal.fecha) }}</span>
                  </p>
                </li>
              </ul>
              <div v-if="data.ejerciciosDia?.some(e => e.sesion === session.id)" class="progress-charts">
                <MetricChart caption type="bar" :title="t('dashboardProgress.setChart')" :unit="t('dashboardProgress.sets')" :labels="data.ejerciciosDia.filter(e => e.sesion === session.id).map(name)" :values="data.ejerciciosDia.filter(e => e.sesion === session.id).map(e => e.series)" />
                <MetricChart v-if="data.ejerciciosDia.some(e => e.sesion === session.id && e.repeticiones !== null)" caption type="bar" :title="t('dashboardProgress.repChart')" :unit="t('dashboardProgress.reps')" :labels="data.ejerciciosDia.filter(e => e.sesion === session.id && e.repeticiones !== null).map(name)" :values="data.ejerciciosDia.filter(e => e.sesion === session.id && e.repeticiones !== null).map(e => e.repeticiones!)" />
                <MetricChart v-if="data.ejerciciosDia.some(e => e.sesion === session.id && e.carga !== null)" caption type="bar" :title="t('dashboardProgress.maxLoad')" unit="kg" :labels="data.ejerciciosDia.filter(e => e.sesion === session.id && e.carga !== null).map(name)" :values="data.ejerciciosDia.filter(e => e.sesion === session.id && e.carga !== null).map(e => e.carga!)" />
              </div>
              <details v-if="data.cambiosDia?.some(s => s.sesion === session.id)" class="daily-comparison">
                <summary>{{ t('dashboardProgress.priorSession') }}</summary>
                <div class="progress-charts">
                  <MetricChart
                    v-for="signal in data.cambiosDia.filter(s => s.sesion === session.id)" :key="signal.id + ':' + signal.metrica"
                    caption type="bar" :title="name(signal)" :unit="signal.metrica === 'CARGA' ? 'kg' : t('dashboardProgress.reps')"
                    :labels="[dateLabel(signal.fecha!), dateLabel(session.fecha)]" :values="[signal.antes!, signal.despues!]"
                  />
                </div>
              </details>
            </section>
          </template>
          <div class="progress-charts">
            <section v-if="period !== 'DIA'" class="flow-panel">
              <h2>{{ activityTitle }}</h2>
              <MetricChart type="bar" :title="activityTitle" :unit="t('dashboardProgress.sessions')" :labels="activityLabels" :values="activity.map(p => p.sesiones)" />
            </section>
            <section v-if="period === 'SEMANA' && data.frecuencia?.length" class="flow-panel">
              <h2>{{ t('dashboardProgress.weeklyFrequency') }}</h2>
              <MetricChart type="line" :title="t('dashboardProgress.weeklyFrequency')" :unit="t('dashboardProgress.sessions')" :labels="data.frecuencia.map(p => dateLabel(p.fecha))" :values="data.frecuencia.map(p => p.sesiones)" />
            </section>
            <section v-if="period === 'HISTORICO'" class="flow-panel">
              <h2>{{ t('dashboardProgress.timeline') }}</h2>
              <MetricChart type="line" :title="t('dashboardProgress.timeline')" :unit="t('dashboardProgress.sessions')" :labels="activityLabels" :values="cumulative" />
            </section>
            <section v-if="data.musculos.length" class="flow-panel">
              <h2>{{ t('round.distribution') }}</h2>
              <MetricChart type="doughnut" :title="t('round.distribution')" :unit="t('dashboardProgress.exercises')" :labels="data.musculos.map(muscle)" :values="data.musculos.map(m => m.realizados)" />
            </section>
            <section v-if="data.comparacion" class="flow-panel">
              <h2>{{ t('dashboardProgress.comparison') }}</h2>
              <template v-if="data.comparacion.anterior.sesiones && data.comparacion.reciente.sesiones">
                <MetricChart
                  type="bar" :title="t('dashboardProgress.comparison')" :unit="t('dashboardProgress.sessions')"
                  :labels="[t('periodProgress.previous'), t('periodProgress.recent')]"
                  :values="[data.comparacion.anterior.sesiones, data.comparacion.reciente.sesiones]"
                />
                <p>{{ t('periodProgress.sessionChange', { change: (data.comparacion.reciente.sesiones - data.comparacion.anterior.sesiones).toLocaleString(locale, { signDisplay: 'exceptZero' }) }) }}</p>
                <small>{{ dateLabel(data.comparacion.anterior.inicio) }} – {{ dateLabel(data.comparacion.anterior.fin) }} / {{ dateLabel(data.comparacion.reciente.inicio) }} – {{ dateLabel(data.comparacion.reciente.fin) }}</small>
              </template>
              <p v-else>
                {{ t('dashboardProgress.noComparison') }}
              </p>
            </section>
            <section v-if="data.comparacion" class="flow-panel">
              <h2>{{ t(period === 'SEMANA' ? 'dashboardProgress.verified' : 'dashboardProgress.results') }}</h2>
              <p v-if="!comparedSignals.length">
                {{ t(signals.some(signal => signal.metrica) ? 'dashboardProgress.noIncreases' : 'dashboardProgress.noComparison') }}
              </p>
              <ul v-else class="recorded-exercises">
                <li v-for="signal in comparedSignals" :key="signal.id + ':' + signal.metrica">
                  <strong>{{ name(signal) }}</strong>
                  <span>{{ t('dashboardProgress.states.' + signal.estado) }}</span>
                  <span v-if="signal.metrica">{{ evidence(signal) }}</span>
                </li>
              </ul>
              <MetricChart
                v-if="period === 'SEMANA' && improvements.length" caption type="bar"
                :title="t('dashboardProgress.verifiedChange')" unit="%"
                :labels="improvements.map(signal => name(signal) + ' · ' + t('trends.metrics.' + signal.metrica))"
                :values="improvements.map(signal => Math.round((signal.despues! / signal.antes! - 1) * 1000) / 10)"
              />
            </section>
          </div>
          <section v-if="data.ejercicios?.length" class="flow-panel">
            <h2>{{ t('dashboardProgress.exerciseHistory') }}</h2>
            <label class="date-picker" for="load-exercise">{{ t('flow.exercises') }}
              <select id="load-exercise" v-model.number="exercise">
                <option :value="0">{{ t('round.chooseHistoryExercise') }}</option>
                <option v-for="item in data.ejercicios" :key="item.id" :value="item.id">{{ name(item) }}</option>
              </select>
            </label>
            <p v-if="observing" role="status">
              {{ t('ex.loading') }}
            </p>
            <p v-else-if="observationError" role="alert">
              {{ t('flow.loadError') }}
            </p>
            <template v-else-if="exercise">
              <p v-if="Math.max(loadPoints.length, repPoints.length) < 2">
                {{ t('dashboardProgress.insufficient') }}
              </p>
              <p v-if="loadPoints.length || repPoints.length">
                {{ t('dashboardProgress.observedHelp') }}
              </p>
              <div class="progress-charts">
                <MetricChart v-if="loadPoints.length" caption type="line" :title="t('dashboardProgress.maxLoad')" unit="kg" :labels="loadPoints.map(p => dateLabel(p.fecha))" :values="loadPoints.map(p => p.carga!)" />
                <MetricChart v-if="repPoints.length" caption type="line" :title="t('dashboardProgress.maxReps')" :unit="t('dashboardProgress.reps')" :labels="repPoints.map(p => dateLabel(p.fecha))" :values="repPoints.map(p => p.repeticiones!)" />
              </div>
            </template>
          </section>
        </template>
        <section v-if="(data.pesoCorporal?.length ?? 0) >= 2" class="flow-panel">
          <h2>{{ t('dashboardProgress.bodyWeight') }}</h2>
          <MetricChart type="line" :title="t('dashboardProgress.bodyWeight')" unit="kg" :labels="data.pesoCorporal!.map(p => dateLabel(p.fecha))" :values="data.pesoCorporal!.map(p => p.peso)" />
        </section>
        <section v-if="period === 'HISTORICO' && data.historial?.length" class="flow-panel">
          <h2>{{ t('flow.history') }}</h2>
          <ol id="recent-workouts" class="history-list">
            <li v-for="workout in data.historial.slice(0, visibleWorkouts)" :key="workout.id">
              <div><RouterLink :to="summaryPath(workout)">{{ workout.nombre }}</RouterLink><p>{{ dateLabel(workout.fecha) }} · {{ t('flow.states.' + workout.estado) }}</p></div>
              <p v-if="workout.duracion !== null">
                {{ t('dashboardProgress.minutes', { value: Math.round(workout.duracion / 60) }) }}
              </p>
            </li>
          </ol>
          <p v-if="historyError" role="alert">
            {{ t('flow.loadError') }}
          </p>
          <div v-if="hasOlderWorkouts || data.historial.length > historyStep" class="profile-actions">
            <button
              v-if="visibleWorkouts < data.historial.length || hasOlderWorkouts" class="secondary" type="button"
              aria-controls="recent-workouts" :disabled="historyBusy" @click="showMoreWorkouts"
            >
              {{ t(historyBusy ? 'ex.loading' : 'dashboardProgress.moreWorkouts') }}
            </button>
            <button
              v-if="visibleWorkouts > historyStep && data.historial.length > historyStep" class="text-button" type="button"
              aria-controls="recent-workouts" @click="visibleWorkouts = historyStep; historyError = false"
            >
              {{ t('dashboardProgress.fewerWorkouts') }}
            </button>
          </div>
        </section>
      </template>
    </div>
  </AppLayout>
</template>

<style scoped>
.progress-page { display: grid; gap: 1rem; }
.progress-page h1 { margin-block: 0; }
.progress-page .flow-panel { margin: 0; }
.progress-page .flow-panel > h2:first-child { margin-top: 0; }
.progress-controls { display: flex; flex-wrap: wrap; align-items: end; justify-content: space-between; gap: 1rem; }
.period-picker { display: flex; flex-wrap: wrap; gap: .5rem; }
.period-picker button, .period-picker .primary { min-height: 44px; padding: .65rem 1rem; }
.date-picker { display: grid; gap: .35rem; width: min(100%, 16rem); }
.date-picker input, .date-picker select { min-width: 0; width: 100%; }
.period-range { margin: 0; color: var(--muted); }
.progress-metrics { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 10rem), 1fr)); gap: .75rem; }
.progress-metrics h2 { margin: 0 0 .45rem; color: var(--muted); font-size: .9rem; }
.progress-metrics strong { font-size: 1.45rem; color: var(--accent); }
.progress-charts { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1rem; }
.progress-charts > * { min-width: 0; }
.progress-charts > :only-child { grid-column: 1 / -1; }
.progress-page :deep(figure) { margin-inline: 0; }
.progress-page :deep(figcaption) { font-weight: 650; margin-bottom: .6rem; }
.recorded-exercises { padding: 0; margin: 0; list-style: none; }
.recorded-exercises li { display: flex; flex-wrap: wrap; align-items: baseline; gap: .4rem .8rem; padding-block: .75rem; border-bottom: 1px solid var(--line); }
.recorded-exercises li p { width: 100%; margin: 0; }
.recorded-exercises li span { color: var(--muted); }
.daily-comparison { margin-top: 1rem; }
.daily-comparison summary { cursor: pointer; font-weight: 650; }
@media (max-width: 720px) {
  .progress-charts { grid-template-columns: 1fr; }
  .period-picker { display: grid; width: 100%; grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .progress-metrics .flow-panel { padding: .8rem; }
}
</style>
