<script setup lang="ts">
import { vQuantity } from '../components/quantity'
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import BackLink from '../components/common/BackLink.vue'
import ExercisePicker from '../components/ExercisePicker.vue'
import ExerciseVisual from '../components/ExerciseVisual.vue'
import AppLayout from '../layouts/AppLayout.vue'
import { ApiError } from '../api/client'
import { useMlReadiness } from '../api/mlReadiness'
import { discardIa, generateIa, getYesterdayNotices, routineValid, saveIa, type AutomaticIaProposal, type RoutineExercise, type PhysicalAttributeEvaluation, type YesterdayNotice } from '../api/training'
import { getExercise, metadata, type Exercise, type Metadata } from '../api/exercises'
import { availability, getTrainingProfile, type TrainingProfile } from '../api/trainingProfile'
import { getGoals, getProfile, profileErrors } from '../api/profile'
import { useAuthStore } from '../stores/auth'
import { useToastStore } from '../stores/toast'

const { t, te, locale } = useI18n()
const router = useRouter(), toast = useToastStore()
const draftKey = `fittrack.routine-draft.${useAuthStore().user?.idUsuario}`
const { state: mlState, start: prepareMl } = useMlReadiness()
const options = ref<Metadata>(), proposal = ref<AutomaticIaProposal>()
const loading = ref(true), error = ref(false)
const busy = ref(false), actionError = ref(''), canRetry = ref(false)
const objective = ref(0), duration = ref<number | string>(45), customMinutes = ref<number | string>(45)
const trainingProfile = ref<TrainingProfile>()
const trainingPlace = ref(''), energy = ref(''), profilePending = ref(false)
const language = (es: string, en: string) => locale.value === 'en' ? en : es
const levels = ['PRINCIPIANTE', 'INTERMEDIO', 'AVANZADO']
const experience = ref('')
const requestedGroups = ref<number[]>([])
const missingFields = ref<string[]>([])
const notices = ref<YesterdayNotice[]>([])
const reviewed = ref(false)
const acknowledgedSessions = ref<number[]>([])
const pendingNotice = computed(() => notices.value.some(notice =>
  notice.sesion !== null && !acknowledgedSessions.value.includes(notice.sesion)))
watch([objective, duration, customMinutes, experience, requestedGroups], () => {
  notices.value = []; reviewed.value = false; acknowledgedSessions.value = []
})
const minutes = computed(() => duration.value === 'custom' ? Number(customMinutes.value) : Number(duration.value))
const editing = ref<number>(), replacing = ref<number>(), confirmDiscard = ref(false)
const title = ref<HTMLElement>(), generateButton = ref<HTMLButtonElement>(), nameInput = ref<HTMLInputElement>()
const visuals = ref<Record<number, Exercise>>({})
const goals = ref<Awaited<ReturnType<typeof getGoals>>>([])
const chosenGoal = computed(() => goals.value.find(g => g.idObjetivo === objective.value))
const routine = computed(() => proposal.value?.dias[0])
const visibleReasons = computed(() => proposal.value?.motivos?.filter(reason =>
  !['PUNTO_DE_PARTIDA', 'FOCO_SEMANAL', 'DISTRIBUCION_SEMANAL', 'NIVEL_TIEMPO'].includes(reason)
  && te('routineIa.reasons.' + reason)) ?? [])
const groups = computed(() => routine.value?.grupos ?? [])
const chosenGroups = computed(() => options.value?.grupos.filter(g => groups.value.includes(g.id)) ?? [])
const validPreferences = computed(() => !missingFields.value.length && !!chosenGoal.value && levels.includes(experience.value)
  && Number.isInteger(minutes.value) && minutes.value >= 20 && minutes.value <= 180)
const replacementGroup = ref(0)
const partial = computed(() => !!proposal.value && proposal.value.cantidadGenerada < proposal.value.cantidadSolicitada)
const level = computed(() => t(`ex.levels.${experience.value}`))
const estimated = computed(() => Math.ceil((300 + (routine.value?.ejercicios ?? []).reduce(
  (seconds, e) => seconds + e.series * (e.repsMax ?? 0) * 4 + (e.series - 1) * e.descanso + 90, 0)) / 60))
const canSave = computed(() => !!routine.value && routineValid(routine.value) && estimated.value <= minutes.value)
const originalReps = ref<Record<number, number | null>>({})
const loadConvention = (code?: string) => code ? t('loadContext.conventions.' + code) : ''
const loadReference = (e: RoutineExercise) => originalReps.value[e.idEjercicio] === e.repsMax
  ? proposal.value?.cargasOrientativas?.[e.idEjercicio] : undefined
const loadReview = (e: RoutineExercise) => originalReps.value[e.idEjercicio] === e.repsMax
  ? proposal.value?.revisionCargas?.[e.idEjercicio] : undefined
const originalDose = ref<Record<number, string>>({})
const doseSignature = (e: RoutineExercise) => JSON.stringify([e.series, e.repsMin, e.repsMax, e.descanso])
const dosage = (e: RoutineExercise) => originalDose.value[e.idEjercicio] === doseSignature(e)
  ? proposal.value?.dosificacion?.[e.idEjercicio] : undefined
const exerciseReasons = (e: RoutineExercise) => originalDose.value[e.idEjercicio] === doseSignature(e)
  ? (proposal.value?.explicacionesEjercicios?.[e.idEjercicio] ?? []).filter(reason => te('exerciseWhy.' + reason)) : []
const dosageReasons = (e: RoutineExercise) => {
  const details = dosage(e)
  if (!details) return []
  const explained = exerciseReasons(e)
  return [...(explained.length ? [] : details.seleccion), ...details.motivos]
    .filter(reason => !explained.includes(reason) && te('dosage.reasons.' + reason))
}
const loadReasons = (e: RoutineExercise) => loadReview(e)?.motivos ?? []
const contextExerciseName = (id: number) => routine.value?.ejercicios.find(e => e.idEjercicio === Number(id))?.nombre || t('physicalContext.exerciseId', { id })
const usedDeclarations = computed(() => proposal.value?.evaluacionFisica?.declaraciones.filter(d => routine.value?.ejercicios.some(e => e.idEjercicio === d.ejercicio)) ?? [])
function physicalValue(name: string, attribute: PhysicalAttributeEvaluation) {
  if (attribute.valor === undefined) return t('routineIa.attributeMissing')
  return name === 'genero' ? t('physicalContext.genders.' + attribute.valor) : t('physicalContext.values.' + name, { value: attribute.valor })
}

function useReference(e: RoutineExercise) {
  const reference = loadReference(e)
  if (reference) { e.notas = t(reference.convencion ? 'loadContext.referenceNote' : 'routineIa.referenceNote', { kg: reference.kg, convention: loadConvention(reference.convencion) }); editing.value = e.idEjercicio }
}
const nameOf = (code: string) => te(`profile.goals.${code}`) ? t(`profile.goals.${code}`) : code
const catalogName = (item?: { codigo: string | null; nombre: string }) => item?.codigo && te(`ex.options.${item.codigo}`) ? t(`ex.options.${item.codigo}`) : item?.nombre ?? '—'
function coverageName(code: string) {
  const group = options.value?.grupos.find(g => g.codigo === (code === 'ABDOMINALES' ? 'CORE' : code))
  return group ? catalogName(group) : code
}
const snapshot = ref('')
const edited = computed(() => JSON.stringify(routine.value) !== snapshot.value)
let alive = true
function rememberDraft() {
  sessionStorage.setItem(draftKey, JSON.stringify({ goal: objective.value, duration: duration.value,
    custom: customMinutes.value, experience: experience.value, groups: requestedGroups.value }))
}
async function load() {
  loading.value = true; error.value = false
  try {
    const [catalog, activeGoals, profile, advanced] = await Promise.all([metadata(), getGoals(), getProfile(), getTrainingProfile().catch(() => undefined)])
    if (alive) {
      profilePending.value = advanced?.pendiente === true
      trainingProfile.value = advanced?.configuracion
      const config = trainingProfile.value
      if (config) {
        trainingPlace.value = config.lugar === 'AMBOS' ? '' : config.lugar
        const { day, days } = availability(config)
        const planned = days[day]
        if (planned != null) {
          duration.value = [30, 45, 60, 90].includes(planned) ? planned : 'custom'
          customMinutes.value = planned
        }
      }
      options.value = catalog
      goals.value = activeGoals
      const validation = profileErrors({ ...profile, nombre: profile.nombre ?? '', apellidos: profile.apellidos ?? '',
        nombreUsuario: profile.nombreUsuario ?? '', fechaNacimiento: profile.fechaNacimiento ?? '',
        idsObjetivos: profile.objetivos.map(goal => goal.idObjetivo) })
      missingFields.value = (['fechaNacimiento', 'pesoKg', 'estaturaCm', 'nivelExperiencia'] as const).filter(field => validation[field])
      if (!['HOMBRE', 'MUJER', 'NO_BINARIO', 'OTRO'].includes(profile.genero ?? '')) missingFields.value.push('genero')
      const draft = sessionStorage.getItem(draftKey)
      if (draft) {
        sessionStorage.removeItem(draftKey)
        const saved = JSON.parse(draft)
        objective.value = activeGoals.some(goal => goal.idObjetivo === saved.goal) ? saved.goal : 0
        duration.value = saved.duration
        customMinutes.value = saved.custom
        experience.value = saved.experience || profile.nivelExperiencia || ''
        requestedGroups.value = catalog.grupos.filter(group => saved.groups.includes(group.id)).map(group => group.id)
      } else {
        objective.value ||= profile.objetivos.find(g => activeGoals.some(a => a.idObjetivo === g.idObjetivo))?.idObjetivo ?? 0
        experience.value ||= profile.nivelExperiencia ?? ''
      }
    }
  } catch {
    if (alive) error.value = true
  } finally { if (alive) loading.value = false }
}
async function perform(action: () => Promise<void>, generation = false) {
  if (busy.value) return
  busy.value = true; actionError.value = ''; canRetry.value = false
  try { await action() }
  catch (e) {
    const status = e instanceof ApiError ? e.status : 0
    actionError.value = !generation ? 'actionError' : status === 503 ? 'unavailable' : status === 502 ? 'invalid' : status === 422 ? 'noProposal' : status === 428 ? 'profileRequired' : status === 409 ? 'reviewYesterday' : 'actionError'
    if (generation && status === 409) { reviewed.value = false; acknowledgedSessions.value = [] }
    if (generation && status === 428) {
      await load()
      if (e instanceof ApiError && e.profileFields?.length) {
        missingFields.value = [...new Set([...missingFields.value, ...e.profileFields])]
      }
      if (missingFields.value.length) actionError.value = ''
    }
    canRetry.value = generation && (status === 0 || status === 503 || status === 504)
    if (canRetry.value) prepareMl()
  } finally { busy.value = false }
}
const generate = () => perform(async () => {
  if (!validPreferences.value || routine.value || mlState.value !== 'ready') return
  if (requestedGroups.value.length && !reviewed.value) {
    notices.value = await getYesterdayNotices(requestedGroups.value)
    reviewed.value = true
    if (notices.value.length) return
  }
  if (pendingNotice.value) return
  const generated = await generateIa({ objetivo: objective.value, minutos: minutes.value, nivel: experience.value,
    ...(trainingPlace.value && { lugar: trainingPlace.value }), ...(energy.value && { energia: energy.value }),
    ...(requestedGroups.value.length ? { grupos: requestedGroups.value, sesionesReconocidas: acknowledgedSessions.value } : {}) })
  if (!alive) return
  originalReps.value = Object.fromEntries((generated.dias[0]?.ejercicios ?? []).map(e => [e.idEjercicio, e.repsMax]))
  originalDose.value = Object.fromEntries((generated.dias[0]?.ejercicios ?? []).map(e => [e.idEjercicio, doseSignature(e)]))
  proposal.value = generated
  snapshot.value = JSON.stringify(generated.dias[0])
  await nextTick()
  title.value?.focus()
  void Promise.all((generated.dias[0]?.ejercicios ?? []).map(async exercise => {
    try {
      const detail = await getExercise(String(exercise.idEjercicio))
      if (alive && proposal.value?.id === generated.id) visuals.value[detail.id] = detail
    } catch { /* The proposal already carries a catalog name and group fallback. */ }
  }))
}, true)
function continueWithoutTraining(session: number) {
  acknowledgedSessions.value = [...acknowledgedSessions.value, session]
  if (!pendingNotice.value) void generate()
}
const save = () => perform(async () => {
  if (!proposal.value || !routine.value || !canSave.value) return
  await saveIa(proposal.value.id, routine.value)
  toast.show('routineIa.saved')
  await router.push('/app/rutinas')
})
const discard = () => perform(async () => {
  if (proposal.value) await discardIa(proposal.value.id)
  proposal.value = undefined; replacing.value = undefined; editing.value = undefined; confirmDiscard.value = false
  visuals.value = {}
  await nextTick()
  generateButton.value?.focus()
})
function replace(exercise: Exercise) {
  const current = routine.value?.ejercicios.find(item => item.idEjercicio === replacing.value)
  if (!current || routine.value?.ejercicios.some(item => item.idEjercicio === exercise.id)) return
  if (!exercise.principales.some(item => groups.value.includes(item.id)) && !exercise.secundarios.some(item => groups.value.includes(item.id))) return
  current.idEjercicio = exercise.id; current.nombre = exercise.nombre; current.nombreEn = null; current.notas = ''
  visuals.value[exercise.id] = exercise; replacing.value = undefined; editing.value = undefined
}
onMounted(() => { void load(); prepareMl() }); onUnmounted(() => { alive = false })
</script>

<template>
  <AppLayout>
    <div class="ia-page">
      <header class="ia-heading">
        <BackLink to="/app/rutinas" />
        <h1>{{ t('round.generateIa') }}</h1>
        <p v-if="!proposal">
          {{ t('routineIa.subtitle') }}
        </p>
      </header>
      <div v-if="mlState === 'preparing'" class="ia-panel ia-notice" role="status">
        <progress :aria-label="t('routineIa.preparing')" />
        <p>{{ t('routineIa.preparing') }} {{ t('routineIa.starting') }}</p>
      </div>
      <div v-else-if="mlState === 'timeout' || mlState === 'error'" class="ia-panel ia-notice">
        <p role="alert">
          {{ t(mlState === 'timeout' ? 'routineIa.prepareTimeout' : 'routineIa.prepareError') }}
        </p>
        <button type="button" class="secondary" @click="prepareMl">
          {{ t('ex.retry') }}
        </button>
      </div>
      <p v-if="loading" role="status">
        {{ t('round.checkingGoals') }}
      </p>
      <section v-else-if="error" class="ia-panel ia-notice">
        <p role="alert">
          {{ t('flow.loadError') }}
        </p>
        <button class="secondary" @click="load">
          {{ t('ex.retry') }}
        </button>
      </section>
      <template v-else>
        <section v-if="missingFields.length" class="ia-panel ia-notice">
          <p role="status">
            {{ t('routineIa.profileRequired') }}
          </p>
          <ul>
            <li v-for="field in missingFields" :key="field">
              {{ t('profile.fields.' + field) }}
            </li>
          </ul>
          <RouterLink class="primary" to="/app/perfil" @click="rememberDraft">{{ t('round.goProfile') }}</RouterLink>
        </section>
        <section v-if="actionError && (!canRetry || mlState === 'ready')" class="ia-panel ia-notice ia-error">
          <p role="alert">
            {{ t(`routineIa.${actionError}`) }}
          </p>
          <button v-if="canRetry && mlState === 'ready'" type="button" class="secondary" :disabled="busy" @click="generate">
            {{ t('ex.retry') }}
          </button>
        </section>

        <section v-if="profilePending" class="ia-panel">
          <h2>{{ language('Completa tu perfil de entrenamiento', 'Complete your training profile') }}</h2>
          <RouterLink to="/app/perfil">{{ language('Abrir perfil', 'Open profile') }}</RouterLink>
        </section>
        <form v-if="!routine && options && !profilePending" class="ia-panel" :aria-busy="busy" @submit.prevent="generate">
          <h2>{{ t('routineIa.preferences') }}</h2>
          <p>{{ t('round.iaOrientative') }}</p>
          <fieldset :disabled="busy">
            <legend class="sr-only">
              {{ t('routineIa.preferences') }}
            </legend>
            <div class="ia-grid">
              <label>{{ t('routineIa.goal') }}
                <select id="ia-objective" v-model.number="objective" required>
                  <option :value="0" disabled>{{ t('profile.choose') }}</option>
                  <option v-for="g in goals" :key="g.idObjetivo" :value="g.idObjetivo">{{ nameOf(g.nombre) }}</option>
                </select>
              </label>
              <label>{{ t('routineIa.duration') }}
                <select id="ia-duration" v-model="duration">
                  <option v-for="n in [30,45,60,90]" :key="n" :value="n">{{ n }} min</option>
                  <option value="custom">{{ t('routineIa.customDuration') }}</option>
                </select>
                <input
                  v-if="duration === 'custom'" id="ia-minutes" v-model.number="customMinutes" v-quantity type="text" inputmode="numeric"
                  min="20" max="180" step="1" required :aria-label="t('routineIa.customDuration')"
                >
              </label>
              <label v-if="trainingProfile">{{ language('Lugar de esta sesión', 'Location for this session') }}
                <select v-model="trainingPlace" required>
                  <option value="">{{ t('profile.choose') }}</option>
                  <option v-if="trainingProfile.lugar !== 'GIMNASIO'" value="CASA">{{ language('Casa', 'Home') }}</option>
                  <option v-if="trainingProfile.lugar !== 'CASA'" value="GIMNASIO">{{ language('Gimnasio', 'Gym') }}</option>
                </select>
              </label>
              <label>{{ language('Energía de hoy (opcional)', 'Energy today (optional)') }}
                <select v-model="energy">
                  <option value="">{{ language('Sin respuesta', 'No answer') }}</option>
                  <option value="CON_ENERGIA">{{ language('Con energía', 'Energized') }}</option>
                  <option value="NORMAL">{{ language('Normal', 'Normal') }}</option>
                  <option value="MENOS_ENERGIA">{{ language('Menos energía', 'Lower energy') }}</option>
                </select>
              </label>
              <label>{{ t('routineIa.level') }}
                <select id="ia-level" v-model="experience" required>
                  <option value="" disabled>{{ t('profile.choose') }}</option>
                  <option v-for="item in levels" :key="item" :value="item">{{ t(`ex.levels.${item}`) }}</option>
                </select>
              </label>
            </div>
            <fieldset class="ia-choice">
              <legend>{{ t('routineIa.optionalGroups') }}</legend>
              <div class="ia-chips">
                <label v-for="group in options.grupos" :key="group.id" class="ia-chip">
                  <input v-model="requestedGroups" type="checkbox" :value="group.id" :disabled="requestedGroups.length >= 15 && !requestedGroups.includes(group.id)">
                  {{ catalogName(group) }}
                </label>
              </div>
            </fieldset>
            <aside v-for="notice in notices" :key="notice.estado + (notice.sesion ?? '')" class="ia-notice">
              <p role="status">
                {{ t('routineIa.yesterday.' + notice.estado, { groups: notice.grupos.map(id => catalogName(options?.grupos.find(group => group.id === id))).join(', ') }) }}
              </p>
              <button v-if="notice.estado === 'PROGRAMADO'" type="button" class="text-button" :aria-label="t('routineIa.dismissNotice')" @click="notices = notices.filter(item => item !== notice)">
                ×
              </button>
              <RouterLink v-if="notice.sesion !== null" :to="{ path: `/app/entrenamientos/${notice.sesion}/pendiente` }" @click="rememberDraft">
                {{ t('analysisHub.viewSession') }}
              </RouterLink>
              <button
                v-if="notice.sesion !== null && !acknowledgedSessions.includes(notice.sesion)" type="button"
                class="secondary" :disabled="busy || !validPreferences || mlState !== 'ready'" @click="continueWithoutTraining(notice.sesion)"
              >
                {{ t('routineIa.skipYesterday') }}
              </button>
            </aside>
            <div class="ia-actions ia-generate-actions">
              <button v-if="!pendingNotice" ref="generateButton" class="primary" :aria-busy="busy" :disabled="busy || !validPreferences || mlState !== 'ready'">
                <span v-if="busy" class="ia-spinner" aria-hidden="true" />
                {{ t(busy ? 'routineIa.generating' : notices.length ? 'routineIa.generateAnyway' : 'routineIa.generate') }}
              </button>
              <span v-if="busy" class="sr-only" role="status">{{ t('routineIa.generating') }}</span>
            </div>
          </fieldset>
        </form>

        <form v-if="routine && proposal" class="ia-result" @submit.prevent="save">
          <section class="ia-panel">
            <header class="ia-result-heading">
              <h2 ref="title" tabindex="-1">
                {{ t('routineIa.result') }}
              </h2>
              <span class="ia-chip">{{ t(partial ? 'routineIa.partial' : 'routineIa.complete') }}</span>
            </header>
            <p v-if="proposal?.perfilAplicado">
              {{ language('Se usaron el tiempo y el equipamiento compatibles con el lugar seleccionado.', 'The routine used the available time and equipment for your selected location.') }}
              <span v-if="proposal.perfilAplicado.evitados">{{ language('Se excluyeron los ejercicios que marcaste para evitar o que todavía no conoces.', 'Exercises you marked to avoid or have not learned were excluded.') }}</span>
            </p>
            <p>{{ t('routineIa.estimated', { estimated, available: minutes }) }}</p>
          </section>
          <fieldset :disabled="busy">
            <legend class="sr-only">
              {{ t('routineIa.result') }}
            </legend>
            <div class="ia-exercises">
              <article v-for="(e, index) in routine.ejercicios" :key="e.idEjercicio" class="ia-panel ia-exercise">
                <header>
                  <ExerciseVisual :exercise="visuals[e.idEjercicio] ?? { nombre: e.nombre ?? '', principales: chosenGroups }" />
                  <div>
                    <h3>{{ locale === 'en' ? e.nombreEn || e.nombre : e.nombre }}</h3><p>{{ visuals[e.idEjercicio]?.principales.map(catalogName).join(', ') || '—' }}</p><p v-if="visuals[e.idEjercicio]?.secundarios.length">
                      {{ t('routineIa.secondary') }}: {{ visuals[e.idEjercicio]?.secundarios.map(catalogName).join(', ') }}
                    </p>
                  </div>
                </header>
                <dl class="ia-facts">
                  <div><dt>{{ t('routineIa.sets') }}</dt><dd>{{ e.series }}</dd></div>
                  <div><dt>{{ t('routineIa.reps') }}</dt><dd>{{ e.repsMin }}–{{ e.repsMax }}</dd></div>
                  <div><dt>{{ t('routineIa.rest') }}</dt><dd>{{ e.descanso }} s</dd></div>
                </dl>
                <p v-if="proposal.ajustesEstatura?.[e.idEjercicio]">
                  {{ proposal.ajustesEstatura[e.idEjercicio][locale.startsWith('es') ? 'es' : 'en'] }}
                  {{ t('physicalContext.heightAlternative') }}
                </p>
                <div v-if="dosage(e)" class="ia-dosage">
                  <p>{{ t('dosage.duration', { seconds: dosage(e)?.segundos }) }}</p>
                  <p>{{ t('dosage.history', { state: t('dosage.states.' + dosage(e)?.historial.estado), days: dosage(e)?.historial.dias }) }}</p>
                  <p v-if="dosage(e)?.rir?.estado === 'REFERENCIA_REPETIDA'" class="rir-reference">
                    {{ t('rir.reference', { min: dosage(e)?.rir?.minimo, max: dosage(e)?.rir?.maximo, days: dosage(e)?.rir?.dias }) }}
                  </p>
                  <p v-else-if="dosage(e)?.rir && dosage(e)?.rir?.estado !== 'SIN_RIR'" class="rir-abstention">
                    {{ t('rir.insufficient') }}
                  </p>
                  <p v-else>
                    {{ t('dosage.effort') }}
                  </p>
                  <details v-if="exerciseReasons(e).length">
                    <summary>{{ t('exerciseWhy.title') }}</summary>
                    <ul>
                      <li v-for="reason in exerciseReasons(e)" :key="reason">{{ t('exerciseWhy.' + reason) }}</li>
                    </ul>
                  </details>
                  <details v-if="dosageReasons(e).length">
                    <summary>{{ t('dosage.title') }}</summary>
                    <ul>
                      <li v-for="reason in dosageReasons(e)" :key="reason">
                        {{ t('dosage.reasons.' + reason) }}
                      </li>
                    </ul>
                  </details>
                </div>
                <p v-else-if="proposal.dosificacion?.[e.idEjercicio]">
                  {{ t('dosage.edited') }}
                </p>
                <p v-if="loadReference(e)">
                  {{ t(loadReference(e)?.convencion ? 'loadContext.reference' : 'routineIa.loadReference',
                       { kg: loadReference(e)?.kg, days: loadReference(e)?.diasComparables, convention: loadConvention(loadReference(e)?.convencion) }) }}
                  <span v-if="loadReference(e)?.fechaReferencia">
                    {{ t('routineIa.loadEvidence', { date: loadReference(e)?.fechaReferencia, reps: loadReference(e)?.repeticionesMinimas }) }}
                  </span>
                </p>
                <p v-else-if="loadReview(e)?.estado === 'EVIDENCIA_CORPORAL'" class="ia-evidencia-corporal">
                  {{ t('routineIa.bodyweightEvidence', { days: loadReview(e)?.diasConRepeticiones }) }}
                </p>
                <p v-else-if="loadReview(e)?.diasEjecucion" class="ia-historial-corporal">
                  {{ t('routineIa.bodyweightHistory', { days: loadReview(e)?.diasEjecucion }) }}
                </p>
                <p v-else>
                  {{ t('routineIa.loadUnknown') }}
                </p>
                <ul v-if="!loadReference(e) && loadReview(e)?.estado !== 'EVIDENCIA_CORPORAL' && loadReasons(e).length" class="ia-load-reasons">
                  <li v-for="reason in loadReasons(e)" :key="reason">
                    {{ t('routineIa.loadReasons.' + reason) }}
                  </li>
                </ul>
                <div v-if="editing === e.idEjercicio" class="ia-grid ia-edit">
                  <label>{{ t('routineIa.sets') }}<input v-model.number="e.series" v-quantity type="text" inputmode="numeric" min="1" max="50" required></label>
                  <label>{{ t('routineIa.minReps') }}<input v-model.number="e.repsMin" v-quantity type="text" inputmode="numeric" min="1" max="50" required></label>
                  <label>{{ t('routineIa.maxReps') }}<input v-model.number="e.repsMax" v-quantity type="text" inputmode="numeric" min="1" max="50" required></label>
                  <label>{{ t('routineIa.restSeconds') }}<input v-model.number="e.descanso" v-quantity type="text" inputmode="numeric" min="0" max="3600" required></label>
                  <label>{{ t('routineIa.loadNotes') }}<textarea v-model="e.notas" maxlength="1000" /></label>
                </div>
                <div class="ia-actions">
                  <button v-if="loadReference(e) && !e.notas" type="button" class="secondary" @click="useReference(e)">
                    {{ t('routineIa.useReference') }}
                  </button>
                  <button type="button" class="secondary" :aria-expanded="editing === e.idEjercicio" @click="editing = editing === e.idEjercicio ? undefined : e.idEjercicio">
                    {{ t(editing === e.idEjercicio ? 'routineIa.done' : 'routineIa.edit') }}
                  </button>
                  <button type="button" class="secondary" :aria-expanded="replacing === e.idEjercicio" @click="replacementGroup = groups[0] ?? 0; replacing = replacing === e.idEjercicio ? undefined : e.idEjercicio">
                    {{ t('routineIa.replace') }}
                  </button>
                  <button type="button" class="secondary" @click="routine.ejercicios.splice(index, 1); replacing = undefined; editing = undefined">
                    {{ t('routineIa.remove') }}
                  </button>
                </div>
                <div v-if="replacing === e.idEjercicio">
                  <label>{{ t('ex.group') }}<select v-model.number="replacementGroup"><option v-for="g in chosenGroups" :key="g.id" :value="g.id">{{ catalogName(g) }}</option></select></label>
                  <ExercisePicker :key="replacementGroup" :fixed-group="replacementGroup" :selected="routine.ejercicios.map(item => item.idEjercicio)" @select="replace" />
                </div>
              </article>
            </div>
            <section class="ia-panel ia-personalization">
              <h3>{{ t('routineIa.contextTitle') }}</h3>
              <p v-if="chosenGroups.length">
                {{ t('routineIa.targetMuscles', { groups: chosenGroups.map(catalogName).join(', ') }) }}
              </p>
              <p>
                {{ t('routineIa.personalization', {
                  goal: chosenGoal ? nameOf(chosenGoal.nombre) : '—',
                  level: proposal.evaluacionFisica?.nivelAplicado ? t('ex.levels.' + proposal.evaluacionFisica.nivelAplicado) : level,
                  minutes,
                }) }}
              </p>
              <template v-if="proposal.evaluacionFisica">
                <p>{{ t('routineIa.reviewedMeasurements') }}</p>
                <p v-if="!proposal.evaluacionFisica.seriesHistoricasConsultadas && !proposal.evaluacionFisica.exposicionesConsultadas">
                  {{ t('routineIa.noHistory') }}
                </p>
                <p v-else>
                  {{ t('routineIa.historyReviewed') }}
                </p>
              </template>
              <p v-if="routine.ejercicios.some(e => dosage(e)?.motivos.includes('DESEMPENO_COMPARABLE_SIN_SUBIR_KG'))">
                {{ t('routineIa.historyUsed') }}
              </p>
              <details v-if="proposal.contextoIndividual || proposal.evaluacionFisica" class="ia-context">
                <summary>{{ t('routineIa.contextDetails') }}</summary>
                <section v-if="proposal.evaluacionFisica" class="ia-physical-evaluation">
                  <ul>
                    <li v-for="(attribute, name) in proposal.evaluacionFisica.atributos" :key="name" class="ia-physical-attribute">
                      <strong>{{ t('routineIa.attributes.' + name) }}: {{ physicalValue(String(name), attribute) }}</strong>
                      <p v-if="attribute.fecha || !['VALIDO', 'AUSENTE'].includes(attribute.estado)">
                        <span v-if="!['VALIDO', 'AUSENTE'].includes(attribute.estado)">{{ t('physicalContext.states.' + attribute.estado) }} </span>
                        <span v-if="attribute.fecha">{{ t('physicalContext.measuredAt', { date: new Date(attribute.fecha).toLocaleDateString(locale) }) }}</span>
                      </p>
                      <p v-if="name !== 'estatura'">
                        {{ t('physicalContext.rules.' + attribute.regla) }}
                      </p>
                      <p v-if="name !== 'estatura' && attribute.decisionModificada">
                        {{ t('physicalContext.evidenceChanged', { exercises: attribute.ejerciciosAfectados.map(contextExerciseName).join(', ') }) }}
                      </p>
                      <p v-else-if="name !== 'estatura' && attribute.regla !== 'PESO_CORPORAL_COMPATIBLE'">
                        {{ t('physicalContext.noChange') }}
                      </p>
                    </li>
                  </ul>
                  <p v-if="proposal.evaluacionFisica.nivelAplicado && proposal.evaluacionFisica.nivelAplicado !== proposal.evaluacionFisica.nivelConfirmado">
                    {{ t('physicalContext.appliedExperience', { level: t('ex.levels.' + proposal.evaluacionFisica.nivelAplicado) }) }}
                  </p>
                  <p v-if="proposal.evaluacionFisica.equipoLimitado">
                    {{ t('physicalContext.limitedEquipment') }}
                  </p>
                  <ul v-if="usedDeclarations.length">
                    <li v-for="declaration in usedDeclarations" :key="declaration.ejercicio">
                      {{ contextExerciseName(declaration.ejercicio) }}: {{ t('physicalContext.capabilities.' + declaration.experiencia) }} · {{ t('physicalContext.declarations.' + declaration.estado) }}
                    </li>
                  </ul>
                  <ul v-if="Object.keys(proposal.evaluacionFisica.exclusiones).length">
                    <li v-for="(reasons, id) in proposal.evaluacionFisica.exclusiones" :key="id">
                      {{ contextExerciseName(Number(id)) }}: {{ reasons.map(reason => t('physicalContext.exclusions.' + reason)).join('; ') }}
                    </li>
                  </ul>
                </section>
                <ul v-else>
                  <li v-for="(attribute, name) in proposal.contextoIndividual?.atributosFisicos" :key="name">
                    {{ t('routineIa.attributes.' + name) }}:
                    {{ t('routineIa.attributeUse.' + attribute.uso) }}
                    <span v-if="!attribute.presente"> {{ t('routineIa.attributeMissing') }}</span>
                  </li>
                </ul>
              </details>
              <ul v-if="visibleReasons.length" class="ia-motivos">
                <li v-for="reason in visibleReasons" :key="reason">
                  {{ t(`routineIa.reasons.${reason}`) }}
                </li>
              </ul>
              <p v-if="proposal.gruposSinCobertura.length" role="status">
                {{ t('routineIa.uncovered', { groups: proposal.gruposSinCobertura.map(coverageName).join(', ') }) }}
              </p>
              <p>{{ t('routineIa.contextLimits') }}</p>
              <p>{{ t('routineIa.estimateBasis') }}</p>
              <aside v-if="proposal.presupuestoTiempo" class="ia-time-explanation">
                <p>{{ t('dosage.timeLimit', { available: minutes, selected: routine.ejercicios.length }) }}</p>
              </aside>
            </section>
            <section v-if="partial" class="ia-panel ia-notice ia-partial">
              <h3>{{ t('routineIa.partial') }}</h3>
              <p role="status">
                {{ t('routineIa.partialDescription', { found: proposal.cantidadGenerada, requested: proposal.cantidadSolicitada }) }}
              </p>
              <div class="ia-actions">
                <button type="button" class="secondary" @click="nameInput?.focus()">
                  {{ t('routineIa.continue') }}
                </button>
                <button type="button" class="secondary" :disabled="busy" @click="edited ? confirmDiscard = true : discard()">
                  {{ t('routineIa.adjust') }}
                </button>
              </div>
            </section>
            <aside class="ia-panel ia-notice">
              <p>{{ t('routineIa.guidance') }}</p>
            </aside>
            <section class="ia-panel">
              <label for="ia-name">{{ t('routineIa.name') }}</label>
              <input id="ia-name" ref="nameInput" v-model="routine.nombre" maxlength="150" required>
            </section>
            <p v-if="estimated > minutes" role="status">
              {{ t('routineIa.overBudget') }}
            </p>
            <div class="ia-panel ia-actions">
              <button class="primary" :aria-busy="busy" :disabled="busy || !canSave">
                {{ t('routineIa.save') }}
              </button>
              <button type="button" class="secondary" @click="edited ? confirmDiscard = true : discard()">
                {{ t('routineIa.discard') }}
              </button>
            </div>
            <section v-if="confirmDiscard" class="ia-panel ia-notice" aria-live="polite">
              <p>{{ t('routineIa.confirm') }}</p>
              <div class="ia-actions">
                <button type="button" class="secondary" @click="discard">
                  {{ t('routineIa.discard') }}
                </button>
                <button type="button" class="secondary" @click="confirmDiscard = false">
                  {{ t('routineIa.keep') }}
                </button>
              </div>
            </section>
          </fieldset>
        </form>
      </template>
    </div>
  </AppLayout>
</template>

<style scoped>
.ia-page { max-width: 68rem; margin-inline: auto; display: grid; gap: 1rem; }
.ia-heading h1 { margin: .6rem 0 .25rem; }
.ia-page p { margin: 0; color: var(--muted); }
.ia-panel { display: grid; gap: .9rem; padding: clamp(1rem, 2.4vw, 1.6rem); background: var(--surface); border: 1px solid var(--line); border-radius: 1rem; min-width: 0; }
.ia-panel h2, .ia-panel h3 { margin: 0; }
.ia-context summary { cursor: pointer; }
.ia-page fieldset { min-width: 0; border: 0; padding: 0; margin: 0; }
.ia-grid, .ia-exercises { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1rem; }
.ia-page label { display: grid; align-content: start; gap: .4rem; }
.ia-page input:not([type=checkbox]), .ia-page select { width: 100%; min-height: 2.65rem; min-width: 0; }
.ia-facts { display: flex; flex-wrap: wrap; gap: .65rem; margin: 0; }
.ia-facts > div { flex: 1 1 8rem; padding: .65rem .8rem; border-radius: .65rem; background: var(--surface-secondary); min-width: 0; }
.ia-facts dt { color: var(--muted); font-size: .85rem; }
.ia-facts dd { margin: .2rem 0 0; font-weight: 650; overflow-wrap: anywhere; }
.ia-chips, .ia-actions { display: flex; flex-wrap: wrap; align-items: center; gap: .55rem; }
.ia-chip { display: inline-flex; align-items: center; gap: .3rem; padding: .32rem .7rem; border-radius: 999px; border: 1px solid var(--line); background: var(--surface-secondary); color: var(--text); font-size: .86rem; }
.ia-page .ia-choice .ia-chip { display: inline-flex; align-items: center; cursor: pointer; }
.ia-choice legend { margin-bottom: .4rem; }
.ia-generate-actions { margin-top: .75rem; }
.ia-grid + .ia-actions { margin-top: 1rem; }
.ia-result, .ia-result > fieldset { display: grid; gap: 1rem; }
.ia-result-heading { display: flex; align-items: center; flex-wrap: wrap; gap: .65rem; }
.ia-exercise { align-content: start; }
.ia-exercise header { display: flex; align-items: center; gap: .8rem; overflow-wrap: anywhere; }
.ia-exercise :deep(.exercise-visual) { flex: 0 0 3.5rem; width: 3.5rem; height: 3.5rem; min-height: 0; }
.ia-exercise .ia-facts > div { flex-basis: 4rem; }
.ia-exercise:has(.picker) { grid-column: 1 / -1; }
.ia-notice { border-inline-start: .25rem solid var(--accent); }
.ia-partial { border-inline-start-color: var(--warning); }
.ia-error { border-inline-start-color: var(--danger); }
.ia-actions button, .ia-actions a { min-height: 2.65rem; }
.ia-spinner { display: inline-block; vertical-align: middle; margin-inline-end: .3rem; width: .95rem; height: .95rem; border: 2px solid currentColor; border-inline-end-color: transparent; border-radius: 50%; animation: ia-spin .8s linear infinite; }
@keyframes ia-spin { to { transform: rotate(360deg); } }
@media (prefers-reduced-motion: reduce) { .ia-spinner { animation: none; } }
@media (max-width: 650px) {
  .ia-grid, .ia-exercises { grid-template-columns: minmax(0, 1fr); }
  .ia-actions > * { flex: 1 1 auto; }
}
</style>
