<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { useI18n } from 'vue-i18n'
import BackLink from '../components/common/BackLink.vue'
import ExercisePicker from '../components/ExercisePicker.vue'
import ExerciseVisual from '../components/ExerciseVisual.vue'
import AppLayout from '../layouts/AppLayout.vue'
import { ApiError } from '../api/client'
import { useMlReadiness } from '../api/mlReadiness'
import { discardIa, generateIa, getIaContext, routineValid, saveIa, type IaContext, type IaProposal } from '../api/training'
import { getExercise, metadata, type Exercise, type Metadata } from '../api/exercises'
import { getGoals } from '../api/profile'
import { useToastStore } from '../stores/toast'

const { t, te, locale } = useI18n()
const router = useRouter(), toast = useToastStore()
const { state: mlState, start: prepareMl } = useMlReadiness()
const data = ref<IaContext>(), options = ref<Metadata>(), proposal = ref<IaProposal>()
const loading = ref(true), blocked = ref(false), error = ref(false)
const busy = ref(false), actionError = ref(''), canRetry = ref(false)
const objectives = ref<number[]>([]), groups = ref<number[]>([]), minutes = ref(45)
const editing = ref<number>(), replacing = ref<number>(), confirmDiscard = ref(false)
const title = ref<HTMLElement>(), generateButton = ref<HTMLButtonElement>(), nameInput = ref<HTMLInputElement>()
const visuals = ref<Record<number, Exercise>>({})
const goals = ref<Awaited<ReturnType<typeof getGoals>>>([])
const chosenGoals = computed(() => goals.value.filter(g => objectives.value.includes(g.idObjetivo)))
const chosenGroups = computed(() => options.value?.grupos.filter(g => groups.value.includes(g.id)) ?? [])
const validPreferences = computed(() => !!(objectives.value.length && groups.value.length && data.value?.experiencia))
const replacementGroup = ref(0)
const routine = computed(() => proposal.value?.dias[0])
const partial = computed(() => !!proposal.value && proposal.value.cantidadGenerada < proposal.value.cantidadSolicitada)
const level = computed(() => data.value?.experiencia ? t(`ex.levels.${data.value.experiencia}`) : t('ex.none'))
const nameOf = (code: string) => te(`profile.goals.${code}`) ? t(`profile.goals.${code}`) : code
const catalogName = (item?: { codigo: string | null; nombre: string }) => item?.codigo && te(`ex.options.${item.codigo}`) ? t(`ex.options.${item.codigo}`) : item?.nombre ?? '—'
const snapshot = ref('')
const edited = computed(() => JSON.stringify(routine.value) !== snapshot.value)
let alive = true
async function load() {
  loading.value = true; error.value = false; blocked.value = false
  try {
    const value = await getIaContext()
    if (alive) data.value = value
    const [catalog, activeGoals] = await Promise.all([metadata(), getGoals()])
    if (alive) { options.value = catalog; goals.value = activeGoals; objectives.value = value.objetivos.filter(g => activeGoals.some(a => a.idObjetivo === g.idObjetivo)).map(g => g.idObjetivo) }
  } catch (e) {
    if (alive) { blocked.value = e instanceof ApiError && e.status === 409; error.value = !blocked.value }
  } finally { if (alive) loading.value = false }
}
async function perform(action: () => Promise<void>, generation = false) {
  if (busy.value) return
  busy.value = true; actionError.value = ''; canRetry.value = false
  try { await action() }
  catch (e) {
    const status = e instanceof ApiError ? e.status : 0
    actionError.value = !generation ? 'actionError' : status === 503 ? 'unavailable' : status === 502 ? 'invalid' : status === 422 ? 'noProposal' : 'actionError'
    canRetry.value = generation && (status === 0 || status === 503 || status === 504)
    if (canRetry.value) prepareMl()
  } finally { busy.value = false }
}
const generate = () => perform(async () => {
  if (!validPreferences.value || routine.value || mlState.value !== 'ready') return
  const generated = await generateIa({ objetivos: objectives.value, grupos: groups.value, minutos: minutes.value })
  if (!alive) return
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
const save = () => perform(async () => {
  if (!proposal.value || !routine.value || !routineValid(routine.value)) return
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
  current.idEjercicio = exercise.id; current.nombre = exercise.nombre; current.nombreEn = null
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
        <p>{{ t('routineIa.subtitle') }}</p>
      </header>
      <div v-if="mlState === 'preparing'" class="ia-panel ia-notice" role="status">
        <progress :aria-label="t('routineIa.preparing')" />
        <p>{{ t('routineIa.preparing') }} {{ t('routineIa.starting') }}</p>
      </div>
      <div v-else-if="mlState === 'timeout' || mlState === 'error'" class="ia-panel ia-notice">
        <p role="alert">{{ t(mlState === 'timeout' ? 'routineIa.prepareTimeout' : 'routineIa.prepareError') }}</p>
        <button type="button" class="secondary" @click="prepareMl">{{ t('ex.retry') }}</button>
      </div>
      <p v-if="loading" role="status">
        {{ t('round.checkingGoals') }}
      </p>
      <section v-else-if="blocked" class="ia-panel ia-notice">
        <p role="alert">
          {{ t('round.goalsRequired') }}
        </p>
        <RouterLink class="primary exercise-action" to="/app/perfil">{{ t('round.goProfile') }}</RouterLink>
      </section>
      <section v-else-if="error" class="ia-panel ia-notice">
        <p role="alert">
          {{ t('flow.loadError') }}
        </p>
        <button class="secondary" @click="load">
          {{ t('ex.retry') }}
        </button>
      </section>
      <template v-else-if="data">
        <section v-if="!routine" class="ia-panel" aria-labelledby="ia-profile">
          <h2 id="ia-profile">
            {{ t('routineIa.profile') }}
          </h2>
          <dl class="ia-facts">
            <div>
              <dt>{{ t('profile.fields.idsObjetivos') }}</dt><dd class="ia-chips">
                <span v-for="goal in data.objetivos" :key="goal.idObjetivo" class="ia-chip">{{ nameOf(goal.nombre) }}</span>
              </dd>
            </div>
            <div><dt>{{ t('routineIa.level') }}</dt><dd>{{ level }}</dd></div>
            <div><dt>{{ t('round.availability') }}</dt><dd>{{ data.disponibilidad ? t('routineIa.days', { count: data.disponibilidad }) : '—' }}</dd></div>
          </dl>
        </section>

        <section v-if="actionError && (!canRetry || mlState === 'ready')" class="ia-panel ia-notice ia-error">
          <p role="alert">
            {{ t(`routineIa.${actionError}`) }}
          </p>
          <button v-if="canRetry && mlState === 'ready'" type="button" class="secondary" :disabled="busy" @click="generate">
            {{ t('ex.retry') }}
          </button>
        </section>

        <form v-if="!routine && options" class="ia-panel" :aria-busy="busy" @submit.prevent="generate">
          <h2>{{ t('routineIa.preferences') }}</h2>
          <p>{{ t('round.iaOrientative') }}</p>
          <fieldset :disabled="busy">
            <legend class="sr-only">
              {{ t('routineIa.preferences') }}
            </legend>
            <div class="ia-grid">
              <fieldset class="ia-choice">
                <legend>{{ t('profile.fields.idsObjetivos') }}</legend>
                <div class="ia-chips">
                  <label v-for="g in goals" :key="g.idObjetivo" class="ia-chip"><input v-model="objectives" type="checkbox" :value="g.idObjetivo">{{ nameOf(g.nombre) }}</label>
                </div>
              </fieldset>
              <fieldset class="ia-choice">
                <legend>{{ t('routineIa.groups') }}</legend>
                <div class="ia-chips">
                  <label v-for="g in options.grupos" :key="g.id" class="ia-chip"><input v-model="groups" type="checkbox" :value="g.id">{{ catalogName(g) }}</label>
                </div>
              </fieldset>
              <label>{{ t('routineIa.duration') }}<select v-model.number="minutes"><option v-for="n in [30,45,60,75,90,120]" :key="n" :value="n">{{ n }} min</option></select></label>
            </div>
            <div class="ia-actions">
              <button ref="generateButton" class="primary" :disabled="busy || !validPreferences || mlState !== 'ready'">
                <span v-if="busy" class="ia-spinner" aria-hidden="true" />
                {{ t(busy ? 'routineIa.generating' : 'routineIa.generate') }}
              </button>
              <span v-if="busy" class="sr-only" role="status">{{ t('routineIa.generating') }}</span>
            </div>
          </fieldset>
        </form>

        <form v-if="routine && proposal" class="ia-result" @submit.prevent="save">
          <section class="ia-panel">
            <header class="ia-result-heading">
              <div>
                <h2 ref="title" tabindex="-1">
                  {{ t('routineIa.result') }}
                </h2><p>{{ t(proposal.modeloAplicado ? 'routineIa.modelDescription' : 'routineIa.domainDescription') }}</p>
              </div>
              <span class="ia-chip">{{ t(partial ? 'routineIa.partial' : 'routineIa.complete') }}</span>
            </header>
            <dl class="ia-facts ia-result-facts">
              <div><dt>{{ t('routineIa.goal') }}</dt><dd>{{ chosenGoals.map(g => nameOf(g.nombre)).join(', ') }}</dd></div>
              <div><dt>{{ t('ex.group') }}</dt><dd>{{ chosenGroups.map(catalogName).join(", ") }}</dd></div>
              <div><dt>{{ t('routineIa.level') }}</dt><dd>{{ level }}</dd></div>
              <div><dt>{{ t('routineIa.duration') }}</dt><dd>{{ t('routineIa.estimated', { estimated: proposal.minutosEstimados, available: minutes }) }}</dd></div>
              <div><dt>{{ t('flow.exercises') }}</dt><dd>{{ routine.ejercicios.length }}</dd></div>
            </dl>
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
          <fieldset :disabled="busy">
            <legend class="sr-only">
              {{ t('routineIa.result') }}
            </legend>
            <section class="ia-panel">
              <label for="ia-name">{{ t('routineIa.name') }}</label>
              <input id="ia-name" ref="nameInput" v-model="routine.nombre" maxlength="150" required>
            </section>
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
                <div v-if="editing === e.idEjercicio" class="ia-grid ia-edit">
                  <label>{{ t('routineIa.sets') }}<input v-model.number="e.series" type="number" min="1" max="50" required></label>
                  <label>{{ t('routineIa.minReps') }}<input v-model.number="e.repsMin" type="number" min="1" max="1000" required></label>
                  <label>{{ t('routineIa.maxReps') }}<input v-model.number="e.repsMax" type="number" min="1" max="1000" required></label>
                  <label>{{ t('routineIa.restSeconds') }}<input v-model.number="e.descanso" type="number" min="0" max="3600" required></label>
                </div>
                <div class="ia-actions">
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
            <div class="ia-panel ia-actions">
              <button class="primary" :disabled="busy || !routineValid(routine)">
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
.ia-grid + .ia-actions { margin-top: 1rem; }
.ia-result, .ia-result > fieldset { display: grid; gap: 1rem; }
.ia-result-heading { display: flex; justify-content: space-between; align-items: flex-start; flex-wrap: wrap; gap: .65rem; }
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
