<script setup lang="ts">
import { vQuantity } from '../components/quantity'
import { onMounted, onUnmounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import BackLink from '../components/common/BackLink.vue'
import AppLayout from '../layouts/AppLayout.vue'
import ExercisePicker from '../components/ExercisePicker.vue'
import { metadata, type Exercise, type Metadata } from '../api/exercises'
import { exerciseName, days, emptyDays, getPlan, getRoutine, routineValid, savePlan, saveRoutine, type Day, type Routine } from '../api/training'
import { ApiError } from '../api/client'
import { useToastStore } from '../stores/toast'
const { t, te } = useI18n(), route = useRoute(), router = useRouter()
const toast = useToastStore()
const form = reactive<Routine>({ nombre: '', descripcion: '', grupos: [], ejercicios: [] })
const catalog = ref<Metadata>({ grupos: [], equipamientos: [] }), selectedDays = ref<Day[]>([])
const lockedDay = ref<Day>()
const loading = ref(true), saving = ref(false), error = ref(''), picker = ref(false)
let alive = true
function add(e: Exercise) { if (form.ejercicios.length < 40 && !form.ejercicios.some(item => item.idEjercicio === e.id)) form.ejercicios.push({ idEjercicio: e.id, nombre: e.nombre, series: 3, repsMin: null, repsMax: null, descanso: 60, unidad: 'KG', notas: '' }) }
function optionalReps(event: Event) {
  const input = event.target as HTMLInputElement
  return input.value === '' ? null : Number(input.value)
}
function move(i: number, delta: number) { const e = form.ejercicios.splice(i, 1)[0]!; form.ejercicios.splice(i + delta, 0, e) }
async function load() {
  try {
    const [m, p] = await Promise.all([metadata(), getPlan()]); if (!alive) return
    catalog.value = m
    lockedDay.value = p.diaBloqueado
    if (route.params.id) { const r = await getRoutine(String(route.params.id)); if (!alive) return; Object.assign(form, r); selectedDays.value = p.dias.filter(d => d.idRutina === r.id).map(d => d.dia) }
  } catch { if (alive) error.value = 'flow.loadError' } finally { if (alive) loading.value = false }
}
async function submit() {
  if (saving.value) return
  error.value = ''
  if (form.ejercicios.some(e => [e.repsMin, e.repsMax].some(reps => reps !== null && (reps < 1 || reps > 50)))) {
    error.value = 'flow.repsRange'
    return
  }
  if (!routineValid(form)) { error.value = 'flow.invalidRoutine'; return }
  saving.value = true
  if (toast.message === 'flow.routineSaved') toast.clear()
  let routineSaved = false
  try {
    const saved = await saveRoutine(form); Object.assign(form, saved); routineSaved = true
    const p = await getPlan()
    const planDays = days.map(dia => {
      const prior = p.dias.find(d => d.dia === dia) ?? emptyDays().find(d => d.dia === dia)!
      if (dia === p.diaBloqueado) return prior
      const idRutina = selectedDays.value.includes(dia) ? saved.id! : prior.idRutina === saved.id ? null : prior.idRutina
      return { dia, idRutina, descanso: idRutina === null }
    })
    if (selectedDays.value.length || p.id) await savePlan({ nombre: p.nombre || t('flow.weeklyPlan'), dias: planDays })
    if (alive) {
      await router.push('/app/rutinas')
      toast.show('flow.routineSaved', 3000)
    }
  } catch (e) { if (alive) error.value = routineSaved ? 'flow.assignmentError' : e instanceof ApiError && e.status === 409 ? 'flow.duplicate' : 'flow.saveError' }
  finally { saving.value = false }
}
onMounted(() => { void load() }); onUnmounted(() => { alive = false })
</script>
<template>
  <AppLayout>
    <BackLink to="/app/rutinas" /><h1>{{ t(form.id ? 'flow.editRoutine' : 'flow.newRoutine') }}</h1><p v-if="loading" role="status">
      {{ t('ex.loading') }}
    </p><p v-if="error" class="error" role="alert">
      {{ t(error) }}
    </p>
    <template v-if="!loading">
      <form class="routine-form" :aria-busy="saving" novalidate @submit.prevent="submit">
        <fieldset :disabled="saving">
          <legend>1. {{ t('ex.group') }}</legend><div class="goal-choices">
            <label v-for="g in catalog.grupos" :key="g.id" class="goal-choice"><input v-model="form.grupos" type="checkbox" :value="g.id">{{ g.codigo && te(`ex.options.${g.codigo}`) ? t(`ex.options.${g.codigo}`) : g.nombre }}</label>
          </div>
        </fieldset>
        <section class="flow-panel">
          <h2>2. {{ t('flow.exercises') }}</h2><button class="secondary" type="button" :disabled="saving" @click="picker = !picker">
            {{ t('flow.addExercise') }}
          </button><ExercisePicker v-if="picker && !saving" :suggested="form.grupos" :selected="form.ejercicios.map(e => e.idEjercicio)" embedded @select="add" /><p v-if="!form.ejercicios.length">
            {{ t('flow.chooseExercises') }}
          </p>
          <article v-for="(e, i) in form.ejercicios" :key="i" class="routine-exercise">
            <h3>{{ i + 1 }}. {{ exerciseName(e) }}</h3><div class="profile-actions">
              <button type="button" class="secondary" :disabled="saving || i === 0" :aria-label="`${t('flow.up')} ${e.nombre}`" @click="move(i, -1)">
                {{ t('flow.up') }}
              </button><button type="button" class="secondary" :disabled="saving || i === form.ejercicios.length - 1" :aria-label="`${t('flow.down')} ${e.nombre}`" @click="move(i, 1)">
                {{ t('flow.down') }}
              </button><button type="button" class="text-button" :disabled="saving" @click="form.ejercicios.splice(i, 1)">
                {{ t('flow.remove') }}
              </button>
            </div><div class="training-inputs">
              <label>{{ t('flow.sets') }}<input v-model.number="e.series" v-quantity type="text" inputmode="numeric" min="1" max="50" required :disabled="saving"></label><label>{{ t('flow.repsMin') }}<input :value="e.repsMin" v-quantity type="text" inputmode="numeric" min="1" max="50" :disabled="saving" @input="e.repsMin = optionalReps($event)"></label><label>{{ t('flow.repsMax') }}<input :value="e.repsMax" v-quantity type="text" inputmode="numeric" min="1" max="50" :disabled="saving" @input="e.repsMax = optionalReps($event)"></label><label>{{ t('flow.restSeconds') }}<input v-model.number="e.descanso" v-quantity type="text" inputmode="numeric" min="0" max="3600" required :disabled="saving"></label><label>{{ t('flow.unit') }}<select v-model="e.unidad" :disabled="saving"><option>KG</option><option>LB</option></select></label><label>{{ t('flow.notes') }}<input v-model="e.notas" maxlength="1000" :disabled="saving"></label>
            </div>
          </article>
        </section>
        <fieldset :disabled="saving">
          <legend>3. {{ t('flow.summary') }}</legend><label>{{ t('ex.nombre') }}<input id="routine-name" v-model="form.nombre" maxlength="150" required></label><label>{{ t('ex.descripcion') }}<input v-model="form.descripcion" maxlength="300"></label><p>{{ t('flow.assignDays') }}</p><div class="goal-choices">
            <label v-for="d in days" :key="d" class="goal-choice"><input v-model="selectedDays" type="checkbox" :value="d" :disabled="d === lockedDay">{{ t(`flow.days.${d}`) }}<small v-if="d === lockedDay">{{ t('flow.todayStates.COMPLETADO') }}</small></label>
          </div><p class="profile-note">
            {{ t('flow.replaceDay') }}
          </p><button class="primary" :aria-busy="saving" :disabled="saving">
            {{ t(saving ? 'ex.saving' : 'ex.save') }}
          </button>
        </fieldset>
      </form>
    </template>
  </AppLayout>
</template>
