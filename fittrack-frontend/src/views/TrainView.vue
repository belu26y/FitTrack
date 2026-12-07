<script setup lang="ts">
import { vQuantity } from '../components/quantity'
import { computed, onMounted, onUnmounted, reactive, ref, shallowRef, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import ExerciseVisual from '../components/ExerciseVisual.vue'
import BackLink from '../components/common/BackLink.vue'
import AppLayout from '../layouts/AppLayout.vue'
import { useNotificationsStore } from '../stores/notifications'
import { useAuthStore } from '../stores/auth'
import { useProfileStore } from '../stores/profile'
import SegmentFields from '../components/SegmentFields.vue'
import LoadContextFields from '../components/LoadContextFields.vue'
import ExercisePicker from '../components/ExercisePicker.vue'
import { addSet, removeSet, blankSegment, closeSession, currentSession, days, getPlan, getSession, getToday, saveSet, setValid, summaryPath, startSession, substitute, type Session, type SegmentInput, type SetInput, type Today } from '../api/training'
const { t } = useI18n(), route = useRoute(), router = useRouter()
const notifications = useNotificationsStore()
const auth = useAuthStore()
const profile = useProfileStore()
const name = computed(() => profile.profile?.nombre || profile.profile?.nombreUsuario || auth.user?.correo.split('@')[0] || '')
const trainsTomorrow = ref(false)
const removing = ref<number>()
const celebrating = ref(false)
const closeLabels = {
  COMPLETADO: { title: 'flow.finish', description: 'flow.finishDescription', confirm: 'flow.confirm' },
  PENDIENTE_COMPLETAR: { title: 'round.defer', description: 'flow.deferDescription', confirm: 'flow.confirmDefer' },
  CANCELADO: { title: 'flow.cancelWorkout', description: 'flow.cancelDescription', confirm: 'flow.confirmCancel' },
}
type CloseAction = keyof typeof closeLabels
const startLabels = { title: 'flow.startTitle', description: 'flow.startDescription', confirm: 'flow.confirm' }
const session = ref<Session>(), today = ref<Today>(), loading = ref(true), saving = ref(false), error = ref(''), index = ref(0), changing = ref(false), confirmation = ref<CloseAction | 'START' | 'REMOVE'>()
const fieldIssue = ref<{ set: string; message: string }>()
const dialogLabels = shallowRef(closeLabels.COMPLETADO)
const isStartDialog = computed(() => dialogLabels.value === startLabels)
const finishDialog = ref<HTMLDialogElement>()
let startTrigger: HTMLElement | undefined
watch(confirmation, action => {
  const dialog = finishDialog.value
  if (!dialog) return
  if (action && !dialog.open) dialog.showModal()
  else if (!action && dialog.open) {
    dialog.close()
    startTrigger?.focus()
    startTrigger = undefined
  }
}, { flush: 'post' })
function openConfirmation(action: CloseAction | 'START', event?: MouseEvent) {
  if (saving.value || confirmation.value) return
  celebrating.value = action === 'COMPLETADO' && readyToSave.value
  error.value = ''
  startTrigger = action === 'START' && event?.currentTarget instanceof HTMLElement ? event.currentTarget : undefined
  dialogLabels.value = action === 'START' ? startLabels : closeLabels[action]
  confirmation.value = action
}
function dismissFinish() {
  if (saving.value) return
  if (confirmation.value === 'START') error.value = ''
  confirmation.value = undefined
}
function finishEscape(event: KeyboardEvent) {
  if (event.key !== 'Escape' || !finishDialog.value?.open) return
  event.preventDefault()
  dismissFinish()
}
const now = ref(Date.now())
const drafts = reactive<Record<string, SetInput>>({})
const editing = reactive<Record<string, boolean>>({})
const exercise = computed(() => session.value?.ejercicios[index.value])
const readonly = computed(() => !['EN_PROGRESO', 'PENDIENTE_COMPLETAR'].includes(session.value?.estado ?? ''))
const total = computed(() => session.value?.ejercicios.reduce((sum, e) => sum + (e.series || e.registros.length), 0) ?? 0)
const validRecord = (r: { repeticiones: number | null; carga: number | null }) =>
  r.repeticiones !== null && r.repeticiones >= 1 && r.repeticiones <= 50 && r.carga !== null
const completed = computed(() => session.value?.ejercicios.reduce((sum, e) => sum + e.registros.filter(validRecord).length, 0) ?? 0)
const registeredAll = computed(() => !readonly.value && total.value > 0 && !!session.value?.ejercicios.every(e =>
  Array.from({ length: e.series || e.registros.length }, (_, i) => e.registros.find(r => r.numero === i + 1))
    .every(r => r && validRecord(r) && setValid(r))))
const readyToSave = computed(() => registeredAll.value && !Object.values(editing).some(Boolean))
const incompleteExercise = computed(() => !!exercise.value
  && exercise.value.registros.filter(validRecord).length < exercise.value.series)
const elapsed = computed(() => session.value?.inicio ? Math.max(0, session.value.duracion ?? Math.floor((now.value - Date.parse(session.value.inicio)) / 1000)) : 0)
function tick() { now.value = Date.now() }
function syncTicker() {
  clearInterval(timer)
  tick()
  if (!document.hidden) timer = setInterval(tick, 1000)
}
let alive = true, timer: ReturnType<typeof setInterval> | undefined
function accept(s: Session, changed?: string, reset = false) {
  const previous = session.value
  if (previous && previous.id === s.id && ['EN_PROGRESO', 'PENDIENTE_COMPLETAR'].includes(s.estado)) {
    for (const item of s.ejercicios ?? []) {
      const match = previous.ejercicios.find(e => e.id === item.id && e.realizado === item.realizado)
      if (item.registrosAnteriores === undefined && match?.registrosAnteriores !== undefined) {
        item.registrosAnteriores = match.registrosAnteriores
      }
    }
  }
  session.value = s
  for (const e of s.ejercicios ?? []) for (let n = 1; n <= (e.series || e.registros.length); n++) {
    const saved = e.registros.find(r => r.numero === n)
    if (!reset && drafts[`${e.id}-${n}`] && changed !== `${e.id}-${n}`) continue
    drafts[`${e.id}-${n}`] = saved ? { ...saved, contextoCarga: saved.contextoCarga ? { ...saved.contextoCarga } : null, segmentos: (saved.segmentos ?? []).map(d => ({ ...d })) } : { ...blankSegment(), unidad: e.unidad || 'KG', segmentos: [] }
    if (changed === `${e.id}-${n}` || reset) editing[`${e.id}-${n}`] = false
  }
}
async function loaded(s: Session) {
  if (s.id && (['COMPLETADO', 'CANCELADO'].includes(s.estado) || s.estado === 'PENDIENTE_COMPLETAR' && route.name !== 'session-complete')) { await router.replace(summaryPath(s)); return }
  accept(s)
}
async function load() {
  fieldIssue.value = undefined
  error.value = ''; loading.value = true
  try {
    if (route.params.id) { const s = await getSession(String(route.params.id)); if (alive) await loaded(s) }
    else { const [s, d] = await Promise.all([currentSession(), getToday()]); if (alive) { today.value = d; if (s.id && !d.completado) await loaded(s) } }
  } catch { if (alive) error.value = 'flow.loadError' } finally { if (alive) loading.value = false }
  if (today.value) void getPlan().then(plan => {
    const day = today.value?.dia
    if (alive && day) trainsTomorrow.value = plan.dias.some(d => d.dia === days[(days.indexOf(day) + 1) % 7] && !d.descanso && d.idRutina)
  }).catch(() => undefined)
}
async function start() {
  if (confirmation.value !== 'START' || saving.value || session.value?.id) return
  saving.value = true; error.value = ''
  try {
    const s = await startSession()
    if (alive) { await loaded(s); confirmation.value = undefined }
  } catch { if (alive) error.value = 'flow.startError' }
  finally { saving.value = false }
}
function nullable(value: unknown) { return value === '' || value === null || value === undefined ? null : Number(value) }
async function record(number: number, event: Event) {
  const e = exercise.value, s = session.value
  if (!e || !s?.id || saving.value) return
  const draft = drafts[`${e.id}-${number}`]!
  const normalize = (d: SegmentInput): SegmentInput => {
    const carga = nullable(d.carga)
    return { repeticiones: nullable(d.repeticiones), carga, unidad: carga === null ? null : d.unidad || 'KG', duracion: nullable(d.duracion), notas: d.notas }
  }
  const input: SetInput = { ...normalize(draft), rir: nullable(draft.rir), segmentos: (draft.segmentos ?? []).map(normalize) }
  fieldIssue.value = undefined
  error.value = ''
  const set = `${e.id}-${number}`
  if (input.repeticiones === null || input.carga === null) {
    fieldIssue.value = { set, message: 'flow.requiredSet' }; return
  }
  if ([input, ...input.segmentos!].some(segment => segment.repeticiones !== null
    && (!Number.isInteger(segment.repeticiones) || segment.repeticiones < 1 || segment.repeticiones > 50))) {
    fieldIssue.value = { set, message: 'flow.repsRange' }; return
  }
  if (!(event.currentTarget as HTMLFormElement).checkValidity()) {
    fieldIssue.value = { set, message: 'round.emptySet' }; return
  }
  if (draft.contextoCarga === null) input.contextoCarga = null
  const context = draft.contextoCarga
  if (context) {
    const corporal = context.equipo === 'CORPORAL'
    if (!context.equipo || !context.convencion || !context.configuracion.trim() || (!corporal && !(Number(input.carga) > 0))
      || (corporal && Number(context.asistenciaKg) > 0 && Number(input.carga) > 0)) {
      error.value = 'loadContext.invalid'; return
    }
    input.contextoCarga = { ...context, configuracion: context.configuracion.trim(), identificacion: context.identificacion?.trim() || null,
      asistenciaKg: corporal ? nullable(context.asistenciaKg) : null, pesoCorporalKg: corporal ? nullable(context.pesoCorporalKg) : null }
  }
  if (!setValid(input)) { error.value = 'round.emptySet'; return }
  const wasReady = registeredAll.value
  saving.value = true; error.value = ''
  try {
    const result = await saveSet(s.id, e.id, number, input)
    if (alive) {
      accept(result, `${e.id}-${number}`)
    }
  }
  catch { if (alive) error.value = 'flow.saveError' } finally { saving.value = false }
  if (alive && !error.value && !wasReady && readyToSave.value) openConfirmation('COMPLETADO')
}
async function replace(id: number) {
  if (!session.value?.id || !exercise.value || saving.value) return
  saving.value = true; error.value = ''
  try { const s = await substitute(session.value.id, exercise.value.id, id); if (alive) { accept(s, undefined, true); changing.value = false } } catch { error.value = 'flow.saveError' } finally { saving.value = false }
}
async function close() {
  if (!session.value?.id || !confirmation.value || confirmation.value === 'START' || confirmation.value === 'REMOVE' || saving.value) return
  if (confirmation.value === 'COMPLETADO' && !readyToSave.value) {
    error.value = 'flow.requiredSet'; return
  }
  saving.value = true; error.value = ''
  try { const s = await closeSession(session.value.id, confirmation.value); if (s.estado === 'COMPLETADO') void notifications.refresh(); if (alive) { accept(s, undefined, true); confirmation.value = undefined; await router.push(summaryPath(s)) } } catch { error.value = 'flow.saveError' } finally { saving.value = false }
}
function requestRemove(number: number) {
  if (saving.value || readonly.value || !exercise.value || exercise.value.series <= 1) return
  removing.value = number
  const draft = drafts[`${exercise.value.id}-${number}`]
  if (exercise.value.registros.some(r => r.numero === number) || (draft && [draft.carga, draft.repeticiones, draft.duracion, draft.rir, draft.notas].some(v => v != null && v !== '') || draft?.segmentos?.length || draft?.contextoCarga)) {
    error.value = ''
    celebrating.value = false
    dialogLabels.value = { title: 'flow.removeSet', description: 'flow.removeSetConfirmation', confirm: 'flow.removeSet' }
    confirmation.value = 'REMOVE'
  } else void remove()
}
async function remove() {
  const s = session.value, e = exercise.value, number = removing.value
  if (!s?.id || !e || !number || saving.value || readonly.value) return
  saving.value = true; error.value = ''
  try {
    const result = await removeSet(s.id, e.id, number)
    if (!alive) return
    for (let n = number; n <= e.series; n++) {
      const key = `${e.id}-${n}`, next = `${e.id}-${n + 1}`
      if (drafts[next]) drafts[key] = drafts[next]!
      else delete drafts[key]
      editing[key] = editing[next] ?? false
    }
    fieldIssue.value = undefined
    accept(result)
    confirmation.value = undefined
  } catch { if (alive) error.value = 'flow.saveError' }
  finally { saving.value = false }
}
async function extra() {
  if (!session.value?.id || !exercise.value || saving.value) return
  saving.value = true; error.value = ''
  try { const s = await addSet(session.value.id, exercise.value.id); if (alive) await loaded(s) } catch { error.value = 'flow.saveError' } finally { saving.value = false }
}
function hasRecord(number: number) { return exercise.value?.registros.some(r => r.numero === number && validRecord(r)) ?? false }
function drop(number: number) { const key = `${exercise.value!.id}-${number}`; const d = drafts[key]!; if (!d.segmentos) d.segmentos = []; if (d.segmentos.length < 63) d.segmentos.push(blankSegment()) }
onMounted(() => {
  void load()
  void profile.load()
  syncTicker()
  document.addEventListener('visibilitychange', syncTicker)
  document.addEventListener('keydown', finishEscape)
})
onUnmounted(() => {
  alive = false
  clearInterval(timer)
  document.removeEventListener('visibilitychange', syncTicker)
  document.removeEventListener('keydown', finishEscape)
})
</script>
<template>
  <AppLayout>
    <BackLink v-if="route.params.id" :to="`/app/entrenamientos/${route.params.id}/pendiente`" /><h1>{{ t(route.name === 'session-complete' ? 'final.completeData' : 'flow.train') }}</h1><p v-if="loading" role="status">
      {{ t('ex.loading') }}
    </p><p v-if="error && !confirmation" class="error" role="alert">
      {{ t(error) }} <button class="text-button" @click="load">
        {{ t('ex.retry') }}
      </button>
    </p>
    <section v-if="!loading && !route.params.id && today?.completado" class="flow-panel workout-complete">
      <h2><span aria-hidden="true">✓</span> {{ t('flow.routineComplete') }}</h2>
      <h3>{{ today.completado.nombre }}</h3>
      <ul>
        <li v-for="group in today.completado.resumen.grupos" :key="group.nombre">
          <ExerciseVisual :exercise="{ nombre: group.nombre, principales: group.codigo ? [{ id: 0, nombre: group.nombre, codigo: group.codigo }] : [] }" />
          {{ group.nombre }}
        </li>
      </ul>
    </section>
    <section v-else-if="!loading && !session?.id && today" class="flow-panel">
      <h2>{{ t(`flow.todayStates.${today.estado}`) }}</h2><template v-if="today.rutina">
        <h3>{{ today.rutina.nombre }}</h3><p>{{ t('flow.exerciseCount', { count: today.rutina.ejercicios.length }) }}</p><button class="primary" aria-haspopup="dialog" :disabled="saving" @click="openConfirmation('START', $event)">
          {{ t('flow.start') }}
        </button>
      </template><RouterLink v-else class="primary exercise-action" to="/app/rutinas">{{ t('flow.planTraining') }}</RouterLink>
    </section>
    <template v-if="session?.id && (route.params.id || !today?.completado)">
      <section class="flow-panel">
        <p class="eyebrow">
          {{ t(`flow.states.${session.estado}`) }}
        </p><h2>{{ session.nombre }}</h2><p>{{ t('flow.elapsed') }}: {{ Math.floor(elapsed / 60) }}:{{ String(elapsed % 60).padStart(2, '0') }}</p><p v-if="session.fin">
          {{ t('flow.finishedAt') }}: {{ new Date(session.fin).toLocaleString() }}
        </p><label for="workout-progress">{{ t('flow.completedSets', { done: completed, total }) }}</label><progress id="workout-progress" :value="completed" :max="total || 1" />
      </section>
      <div class="workout-grid">
        <aside class="flow-panel">
          <h2>{{ t('flow.exercises') }}</h2><ol class="workout-order">
            <li v-for="(e, i) in session.ejercicios" :key="e.id">
              <button class="text-button" :aria-current="index === i ? 'step' : undefined" @click="index = i; changing = false">
                {{ e.nombre }} <span>{{ e.registros.length }}/{{ e.series || e.registros.length }}</span>
              </button>
            </li>
          </ol>
        </aside>
        <section v-if="exercise" class="flow-panel">
          <ExerciseVisual class="training-visual" :exercise="exercise" /><h2>{{ exercise.nombre }}</h2><p v-if="exercise.sustitucion">
            {{ t('flow.substituted', { name: exercise.nombrePlanificado }) }}
          </p><p>{{ t('flow.target', { min: exercise.repsMin || '—', max: exercise.repsMax || '—', rest: exercise.descanso || 0 }) }}</p>
          <details v-if="!readonly && exercise.registrosAnteriores" open>
            <summary>{{ t('flow.previousWorkout') }}</summary>
            <ul v-if="exercise.registrosAnteriores.length">
              <li v-for="item in exercise.registrosAnteriores" :key="item.numero">
                {{ t('flow.setNumber', { number: item.numero }) }}
                <span v-if="item.carga != null"> · {{ item.carga }} {{ item.unidad?.toLowerCase() }}</span>
                <span v-if="item.repeticiones != null"> · {{ item.repeticiones }} {{ t('flow.reps') }}</span>
                <span v-if="item.duracion != null"> · {{ item.duracion }} s</span>
              </li>
            </ul>
            <p v-else>{{ t('flow.noPreviousWorkout') }}</p>
          </details>
          <button v-if="!readonly && !exercise.registros.length" class="secondary" :disabled="saving" @click="changing = !changing">
            {{ t('flow.substitute') }}
          </button><ExercisePicker v-if="changing" @select="e => replace(e.id)" />
          <form v-for="number in (exercise.series || exercise.registros.length)" :key="`${exercise.id}-${number}`" class="set-form" :class="{ completed: hasRecord(number) && !editing[`${exercise.id}-${number}`] }" novalidate @submit.prevent="record(number, $event)">
            <fieldset :disabled="readonly || saving || hasRecord(number) && !editing[`${exercise.id}-${number}`]">
              <legend>{{ hasRecord(number) ? '✓ ' : '' }}{{ t('flow.setNumber', { number }) }} — {{ t(hasRecord(number) ? 'flow.done' : 'flow.pending') }}</legend>
              <SegmentFields v-model="drafts[`${exercise.id}-${number}`]!"
                :show-missing="fieldIssue?.set === `${exercise.id}-${number}` && fieldIssue.message === 'flow.requiredSet'"
                :show-repetition-error="fieldIssue?.set === `${exercise.id}-${number}` && fieldIssue.message === 'flow.repsRange'" />
              <p v-if="fieldIssue?.set === `${exercise.id}-${number}`" class="error" role="alert">
                {{ t(fieldIssue.message) }}
              </p>
              <label :for="`rir-${exercise.id}-${number}`">{{ t('rir.label') }}</label>
              <input :id="`rir-${exercise.id}-${number}`" v-model.number="drafts[`${exercise.id}-${number}`]!.rir" class="rir-input" v-quantity type="text" inputmode="numeric" min="0" max="10" step="1" :aria-describedby="`rir-help-${exercise.id}-${number}`" :placeholder="t('rir.unknown')">
              <p :id="`rir-help-${exercise.id}-${number}`">
                {{ t('rir.help') }}
              </p>
              <LoadContextFields
                v-if="exercise.codigoEquipo && (drafts[`${exercise.id}-${number}`]!.contextoCarga
                  || exercise.codigoEquipo.split(',').includes('CORPORAL') || Number(drafts[`${exercise.id}-${number}`]!.carga) > 0)"
                v-model="drafts[`${exercise.id}-${number}`]!.contextoCarga" :equipment="exercise.codigoEquipo"
              />
              <div v-for="(segment, d) in drafts[`${exercise.id}-${number}`]!.segmentos" :key="d" class="drop-segment">
                <h3>{{ t('round.dropNumber', { number: d + 1 }) }}</h3><SegmentFields v-model="drafts[`${exercise.id}-${number}`]!.segmentos![d]!" />
                <button v-if="!readonly" class="text-button" type="button" @click="drafts[`${exercise.id}-${number}`]!.segmentos!.splice(d, 1)">
                  {{ t('flow.remove') }}
                </button>
              </div>
              <div v-if="!readonly && (!hasRecord(number) || editing[`${exercise.id}-${number}`])" class="profile-actions">
                <button class="secondary" type="button" :disabled="(drafts[`${exercise.id}-${number}`]!.segmentos?.length ?? 0) >= 63" @click="drop(number)">
                  {{ t('round.addDrop') }}
                </button>
                <button class="primary" type="submit">
                  {{ t(hasRecord(number) ? 'round.saveChanges' : 'flow.completeSet') }}
                </button>
              </div>
            </fieldset>
            <button v-if="!readonly && hasRecord(number) && !editing[`${exercise.id}-${number}`]" class="secondary edit-set" type="button" :disabled="saving" @click="editing[`${exercise.id}-${number}`] = true">
              {{ t('round.editSet') }}
            </button>
            <button v-if="!readonly && exercise.series > 1" class="text-button remove-set" type="button" :disabled="saving" @click="requestRemove(number)">
              {{ t('flow.removeSet') }}
            </button>
          </form>
          <button v-if="!readonly" class="secondary add-set" :disabled="saving || exercise.series >= 200" @click="extra">
            {{ t('round.addSet') }}
          </button>
          <div class="profile-actions">
            <button class="secondary" :disabled="index === 0" @click="index--">
              {{ t('ex.previous') }}
            </button><button class="secondary" :disabled="index + 1 >= session.ejercicios.length" @click="incompleteExercise ? error = 'flow.requiredSet' : index++">
              {{ t('ex.next') }}
            </button>
          </div>
        </section>
      </div>
      <div v-if="!readonly" class="profile-actions">
        <button class="primary" aria-haspopup="dialog" :disabled="saving || !completed" @click="openConfirmation('COMPLETADO')">
          {{ t('flow.finish') }}
        </button><button class="secondary defer-workout" aria-haspopup="dialog" :disabled="saving" @click="openConfirmation('PENDIENTE_COMPLETAR')">
          {{ t('round.defer') }}
        </button><button class="secondary" aria-haspopup="dialog" :disabled="saving" @click="openConfirmation('CANCELADO')">
          {{ t('flow.cancelWorkout') }}
        </button>
      </div>
      <RouterLink v-if="readonly" class="text-button" to="/app/progreso">{{ t('flow.progress') }}</RouterLink>
    </template>
    <dialog ref="finishDialog" class="finish-dialog" aria-labelledby="finish-title" aria-describedby="finish-description finish-sets" @cancel.prevent="dismissFinish">
      <header>
        <h2 id="finish-title">
          <span v-if="celebrating" aria-hidden="true">🏆 </span>{{ celebrating ? t('flow.congratulations', { name }) : t(dialogLabels.title) }}
        </h2>
        <button type="button" class="secondary finish-dismiss" :aria-label="t('flow.dismissFinish')" :disabled="saving" @click="dismissFinish">
          ×
        </button>
      </header>
      <p id="finish-description">
        {{ t(celebrating ? (trainsTomorrow ? 'flow.seeTomorrow' : 'flow.seeNextWorkout') : dialogLabels.description) }}
      </p>
      <p v-if="isStartDialog && today?.rutina" id="finish-sets">
        <strong>{{ today.rutina.nombre }}</strong><br>
        {{ t('flow.startExerciseCount', today.rutina.ejercicios.length) }}
      </p>
      <p v-else id="finish-sets">
        {{ t('flow.completedSets', { done: completed, total }) }}
      </p>
      <p v-if="error && confirmation" class="error" role="alert">
        {{ t(error) }}
      </p>
      <div class="finish-actions">
        <button type="button" class="secondary" autofocus :disabled="saving" @click="dismissFinish">
          {{ t(celebrating ? 'flow.keepEditing' : isStartDialog || confirmation === 'REMOVE' ? 'ex.cancel' : 'final.back') }}
        </button>
        <button type="button" class="primary" :aria-busy="saving" :disabled="saving" @click="isStartDialog ? start() : confirmation === 'REMOVE' ? remove() : close()">
          {{ t(saving ? (isStartDialog ? 'flow.starting' : 'ex.saving') : celebrating ? 'flow.saveWorkout' : dialogLabels.confirm) }}
        </button>
      </div>
    </dialog>
  </AppLayout>
</template>

<style scoped>
.workout-complete { border-color: color-mix(in srgb, #18834d 55%, var(--line)); }
.workout-complete h2 span { color: var(--success, #22834c); }
.workout-complete ul { display: flex; flex-wrap: wrap; gap: 16px; padding: 0; list-style: none; }
.workout-complete li { width: 92px; text-align: center; }
.workout-complete .exercise-visual { min-height: 0; }
</style>
