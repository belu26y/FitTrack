<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { getProgressObservations, getSessionSummary, type DashboardExercise, type ProgressDashboard, type SessionExercise } from '../api/training'
import MetricChart from './MetricChart.vue'
import MuscleGroups from './MuscleGroups.vue'
import ProgressMuscleMap from './ProgressMuscleMap.vue'
import ProgressSession from './ProgressSession.vue'
import RecordedSets from './RecordedSets.vue'

const props = defineProps<{ dashboard: ProgressDashboard }>()
const { t, te, locale } = useI18n()
const text = (es: string, en: string) => locale.value === 'en' ? en : es
const label = (code: string) => te('ex.options.' + code) ? t('ex.options.' + code) : props.dashboard.musculos.find(m => m.codigo === code)?.nombre || code
const name = (item: DashboardExercise) => locale.value === 'en' ? item.nombreEn || item.nombre : item.nombre
const normalize = (value: string) => value.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
const date = (value: string, month = false) => new Intl.DateTimeFormat(locale.value, {
  ...(month ? { month: 'short', year: 'numeric' } : { dateStyle: 'medium' }), timeZone: 'UTC',
}).format(new Date(value.slice(0, 10) + 'T00:00:00Z'))
const exercises = computed(() => props.dashboard.ejercicios ?? [])
const muscles = computed(() => props.dashboard.musculos)
const matches = (item: DashboardExercise, code: string) => item.codigosGrupos?.split(',').includes(code)
const comparisonMuscle = ref(''), resultMuscle = ref(''), muscle = ref('')
const comparisonId = ref(0), resultId = ref(0)
const compareQuery = ref(''), resultQuery = ref('')
const compareOptions = computed(() => exercises.value.filter(item => matches(item, comparisonMuscle.value) && normalize(name(item)).includes(normalize(compareQuery.value))))
const resultOptions = computed(() => exercises.value.filter(item => (!resultMuscle.value || matches(item, resultMuscle.value)) && normalize(name(item)).includes(normalize(resultQuery.value))))
watch(comparisonMuscle, () => { comparisonId.value = 0; compareQuery.value = '' })
function updateResultMuscle(code: string) { resultMuscle.value = code; resultId.value = 0; resultQuery.value = '' }

type Observations = Awaited<ReturnType<typeof getProgressObservations>>
const comparison = ref<Observations>(), results = ref<Observations>()
const comparisonFailed = ref(false), resultsFailed = ref(false)
const examples = ref<{ day: string; exercise: SessionExercise }[]>([])
watch(comparisonId, async (id, _, cleanup) => {
  let active = true
  cleanup(() => { active = false })
  comparison.value = undefined
  examples.value = []
  comparisonFailed.value = false
  if (!id) return
  try {
    const data = await getProgressObservations('HISTORICO', '', id)
    const sessions = data.sesionesDetalle ?? []
    const extremes = sessions.length > 1 ? [sessions.at(-1)!, sessions[0]!] : sessions
    const points = await Promise.all(extremes.map(async (entry, index) => {
      const session = await getSessionSummary(String(entry.id))
      const matches = session.ejercicios.filter(e => e.realizado === id && e.registros.length)
      const exercise = index === 0 ? matches[0] : matches.at(-1)
      return session.estado === 'COMPLETADO' && exercise ? { day: entry.fecha, exercise } : null
    }))
    if (active) {
      comparison.value = data
      examples.value = points.filter(point => point !== null)
    }
  } catch { if (active) comparisonFailed.value = true }
})
watch(resultId, async (id, _, cleanup) => {
  let active = true
  cleanup(() => { active = false })
  results.value = undefined
  resultsFailed.value = false
  if (!id) return
  try {
    const rows = await getProgressObservations('HISTORICO', '', id)
    if (active) results.value = rows
  } catch { if (active) resultsFailed.value = true }
})
const metric = ref<'carga' | 'repeticiones' | 'volumen'>('carga')
const points = computed(() => results.value?.evolucion.filter(point => point[metric.value] != null) ?? [])
const numbers = computed(() => {
  if (examples.value.length !== 2) return []
  const first = examples.value[0]!.exercise.registros, last = examples.value[1]!.exercise.registros
  const changes: { title: string; value: number | null; unit?: string }[] = []
  const load = comparison.value?.comparacionHistorica?.medidas.find(measure => measure.metrica === 'CARGA')
  changes.push({ title: t('dashboardProgress.maxLoad'), value: load?.diferencia ?? null, unit: 'kg' })
  if (load?.porcentaje != null) changes.push({ title: text('Cambio porcentual de carga', 'Load change'), value: load.porcentaje, unit: '%' })
  const total = (sets: typeof first) => sets.reduce((acc, set) => acc + (set.repeticiones ?? 0) + (set.segmentos ?? []).reduce((sum, part) => sum + (part.repeticiones ?? 0), 0), 0)
  changes.push({ title: text('Repeticiones totales', 'Total reps'), value: [...first, ...last].every(set => set.repeticiones != null) ? total(last) - total(first) : null })
  changes.push({ title: t('dashboardProgress.sets'), value: last.length - first.length })
  return changes
})
const byMuscle = computed(() => props.dashboard.actividadMuscular?.filter(row => row.codigo === muscle.value) ?? [])
const byMuscleExercises = computed(() => exercises.value.filter(item => matches(item, muscle.value)))
function viewExercise(id: number) {
  updateResultMuscle(muscle.value)
  resultId.value = id
  document.getElementById('exercise-results')?.scrollIntoView({ block: 'start' })
}
</script>

<template>
  <section class="flow-panel history-panel">
    <h2>{{ text('Comparativa de progreso', 'Progress comparison') }}</h2>
    <div class="selectors">
      <label>{{ t('analysisHub.groupLabel') }}
        <select v-model="comparisonMuscle">
          <option value="">{{ text('Seleccionar músculo', 'Select muscle') }}</option>
          <option v-for="item in muscles" :key="item.codigo" :value="item.codigo">{{ label(item.codigo) }}</option>
        </select>
      </label>
      <label>{{ text('Buscar ejercicio realizado', 'Find a performed exercise') }}
        <input v-model="compareQuery" type="search" :disabled="!comparisonMuscle" @input="comparisonId = 0">
      </label>
    </div>
    <ul v-if="comparisonMuscle && !comparisonId && compareOptions.length" class="choices">
      <li v-for="item in compareOptions" :key="item.id"><button type="button" class="text-button" @click="comparisonId = item.id; compareQuery = name(item)">{{ name(item) }}</button></li>
    </ul>
    <p v-if="comparisonMuscle && !comparisonId && !compareOptions.length">{{ t('analysisHub.empty') }}</p>
    <p v-if="comparisonFailed" role="alert">{{ t('flow.loadError') }}</p>
    <p v-else-if="comparisonId && !comparison" role="status">{{ t('ex.loading') }}</p>
    <div v-else class="comparison-cards">
      <article v-for="index in [0, 1]" :key="index">
        <h3>{{ index === 0 ? text('Estado inicial', 'Initial state') : text('Estado actual', 'Current state') }}</h3>
        <ProgressMuscleMap v-if="!comparisonId" v-model="comparisonMuscle" :activity="muscles" compact />
        <template v-else-if="examples[index]">
          <MuscleGroups :groups="[{ codigo: comparisonMuscle }]" />
          <p><strong>{{ date(examples[index]!.day) }}</strong> · {{ examples[index]!.exercise.registros.length }} {{ t('dashboardProgress.sets') }}</p>
          <RecordedSets :exercise="examples[index]!.exercise" />
        </template>
        <p v-else>{{ text('Todavía no hay otro registro para comparar.', 'There is no second record to compare yet.') }}</p>
      </article>
    </div>
    <ul v-if="numbers.length" class="changes">
      <li v-for="change in numbers" :key="change.title"><strong>{{ change.title }}</strong>
        <span v-if="change.value === null">{{ text('Datos insuficientes', 'Insufficient data') }}</span>
        <span v-else-if="change.value === 0">{{ text('Sin cambios', 'No change') }}</span>
        <span v-else>{{ change.value > 0 ? '+' : '' }}{{ change.value.toLocaleString(locale, { maximumFractionDigits: 2 }) }} {{ change.unit }}</span>
      </li>
    </ul>
  </section>

  <section id="exercise-results" class="flow-panel history-panel">
    <h2>{{ t('dashboardProgress.results') }}</h2>
    <div class="selectors">
      <label>{{ t('analysisHub.groupLabel') }}
        <select :value="resultMuscle" @change="updateResultMuscle(($event.target as HTMLSelectElement).value)">
          <option value="">{{ t('analysisHub.allGroups') }}</option>
          <option v-for="item in muscles" :key="item.codigo" :value="item.codigo">{{ label(item.codigo) }}</option>
        </select>
      </label>
      <label>{{ text('Buscar ejercicio realizado', 'Find a performed exercise') }}
        <input v-model="resultQuery" type="search" @input="resultId = 0">
      </label>
    </div>
    <p v-if="!resultOptions.length">{{ t('analysisHub.empty') }}</p>
    <ul v-else class="choices">
      <li v-for="item in resultOptions" :key="item.id">
        <button type="button" class="text-button result-button" :aria-pressed="resultId === item.id" @click="resultId = item.id; resultQuery = name(item)">{{ name(item) }}</button>
      </li>
    </ul>
    <p v-if="resultsFailed" role="alert">{{ t('flow.loadError') }}</p>
    <p v-else-if="resultId && !results" role="status">{{ t('ex.loading') }}</p>
    <template v-else-if="results">
      <p>{{ text('Ejecuciones', 'Performances') }} · {{ exercises.find(item => item.id === resultId)?.realizados ?? results.sesionesDetalle?.length ?? 0 }} ·
        {{ t('dashboardProgress.sets') }} · {{ results.evolucion.reduce((sum, point) => sum + (point.series ?? 0), 0) }}</p>
      <label>{{ text('Métrica', 'Metric') }}
        <select v-model="metric">
          <option value="carga">{{ t('dashboardProgress.maxLoad') }}</option>
          <option value="repeticiones">{{ t('dashboardProgress.maxReps') }}</option>
          <option value="volumen">{{ t('dashboardProgress.loadVolume') }}</option>
        </select>
      </label>
      <MetricChart v-if="points.length" type="line" :title="text('Evolución por fecha', 'Progress by date')" :unit="metric === 'carga' ? 'kg' : metric === 'volumen' ? 'kg·rep' : t('dashboardProgress.reps')"
        :labels="points.map(point => date(point.fecha))" :values="points.map(point => point[metric]!)" />
      <p v-else>{{ t('analysisHub.empty') }}</p>
      <ProgressSession v-for="entry in results.sesionesDetalle" :key="entry.id" :entry="entry" :date="date(entry.fecha)" :exercise="resultId" />
    </template>
  </section>

  <section class="flow-panel history-panel">
    <h2>{{ text('Resultados por músculo', 'Muscle results') }}</h2>
    <label>{{ t('analysisHub.groupLabel') }}
      <select v-model="muscle">
        <option value="">{{ text('Seleccionar músculo', 'Select muscle') }}</option>
        <option v-for="item in muscles" :key="item.codigo" :value="item.codigo">{{ label(item.codigo) }}</option>
      </select>
    </label>
    <template v-if="muscle">
      <MuscleGroups :groups="[{ codigo: muscle }]" />
      <p v-if="!byMuscle.length">{{ t('analysisHub.empty') }}</p>
      <template v-else>
        <p>{{ text('Última sesión', 'Last session') }} · {{ date(byMuscle.at(-1)!.ultima) }}</p>
        <p>{{ t('dashboardProgress.sessions') }} · {{ byMuscle.reduce((sum, row) => sum + row.sesiones, 0) }} ·
          {{ t('dashboardProgress.sets') }} · {{ byMuscle.reduce((sum, row) => sum + row.series, 0) }} ·
          {{ t('dashboardProgress.reps') }} · {{ byMuscle.some(row => row.repeticiones != null) ? byMuscle.reduce((sum, row) => sum + (row.repeticiones ?? 0), 0) : '—' }}</p>
        <MetricChart type="bar" :title="t('dashboardProgress.activity.HISTORICO')" :unit="t('dashboardProgress.sessions')"
          :labels="byMuscle.map(row => date(row.mes, true))" :values="byMuscle.map(row => row.sesiones)" />
      </template>
      <ul class="choices">
        <li v-for="item in byMuscleExercises" :key="item.id"><button type="button" class="text-button" @click="viewExercise(item.id)">{{ name(item) }} · {{ item.realizados ?? '—' }}</button></li>
      </ul>
    </template>
  </section>
</template>

<style scoped>
.history-panel h2 { margin-top: 0; }
.selectors, .comparison-cards { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: .9rem; }
.comparison-cards { margin-block: 1rem; }
.comparison-cards article { padding: .8rem; border: 1px solid var(--line); border-radius: .75rem; min-width: 0; }
.comparison-cards h3 { margin-top: 0; }
.choices, .changes { list-style: none; padding: 0; margin-block: .5rem; }
.choices { max-height: 15rem; overflow: auto; }
.choices button { min-height: 44px; text-align: start; }
.changes { display: flex; flex-wrap: wrap; gap: .6rem 1.3rem; }
.changes li { display: grid; }
@media (max-width: 560px) { .selectors, .comparison-cards { grid-template-columns: 1fr; } }
</style>
