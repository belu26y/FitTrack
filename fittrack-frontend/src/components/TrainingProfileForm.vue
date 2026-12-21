<script setup lang="ts">
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { availability, getTrainingProfile, putTrainingProfile, weekdays, type TrainingProfile } from '../api/trainingProfile'
import { listExercises, metadata, type Metadata, type Exercise } from '../api/exercises'
const { t, te, locale } = useI18n()
const text = (es: string, en: string) => locale.value === 'en' ? en : es
const value = ref<TrainingProfile>()
const options = ref<Metadata>()
const exerciseOptions = ref<Exercise[]>([])
const busy = ref(false), error = ref(false), saved = ref(false)
const equalTime = ref(true), usual = ref(45)
const opened = ref(false), week = ref('')
const chosenWeek = computed(() => value.value?.semanas[week.value] ?? {})
const dictionaries = {
  antiguedad: [['MENOS_6','Menos de 6 meses','Under 6 months'],['DE_6_A_12','De 6 a 12 meses','6 to 12 months'],['DE_1_A_2','De 1 a 2 años','1 to 2 years'],['MAS_2','Más de 2 años','Over 2 years']],
  constancia: [['CONSTANTE','Constante','Consistent'],['INTERMITENTE','Intermitente','Intermittent'],['RETOMANDO','Retomando','Returning'],['COMENZANDO','Comenzando','Starting']],
  lugar: [['GIMNASIO','Gimnasio','Gym'],['CASA','Casa','Home'],['AMBOS','Ambos lugares','Both']],
  modalidad: [['SIN_PREFERENCIA','Sin preferencia','No preference'],['MAQUINAS','Máquinas','Machines'],['LIBRES','Pesos libres','Free weights'],['AMBOS','Ambos','Both']],
  variedad: [['EQUILIBRIO','Equilibrio','Balance'],['HABITUALES','Ejercicios habituales','Familiar exercises'],['VARIEDAD','Mayor variedad','More variety']],
  organizacion: [['AUTOMATICA','Dejar que FITTRACK decida','Let FITTRACK decide'],['COMPLETO','Cuerpo completo','Full body'],['SUPERIOR_INFERIOR','Superior e inferior','Upper and lower'],['ESPECIFICO','Músculos específicos','Specific muscles']],
}
const labels = {
  antiguedad: ['Tiempo entrenando fuerza','Strength training experience'],
  constancia: ['Constancia en los últimos tres meses','Consistency over the past three months'],
  lugar: ['Lugar de entrenamiento','Training location'],
  modalidad: ['Tipo de ejercicio','Exercise type'],
  variedad: ['Variedad de ejercicios','Exercise variety'],
  organizacion: ['Organización del entrenamiento','Training split'],
} as const
const exerciseLists = [['favoritos','Disfruto realizar','I enjoy'],['evitar','Prefiero evitar','I prefer to avoid'],['desconocidos','Todavía no sé realizar','I have not learned']] as const
const dayName = (index: number) => new Intl.DateTimeFormat(locale.value, { weekday: 'long', timeZone: 'UTC' }).format(new Date(Date.UTC(2024,0,index+1)))
const optionName = (option: { codigo: string | null; nombre: string }) => option.codigo && te('ex.options.' + option.codigo) ? t('ex.options.' + option.codigo) : option.nombre
function defaults(): TrainingProfile {
  return { antiguedad: '', constancia: '', lugar: '', habitual: {}, flexible: false, semanas: {},
    casa: { ids: [], otro: '' }, gimnasio: { ids: [], otro: '' }, prioridades: [], modalidad: 'SIN_PREFERENCIA',
    variedad: 'EQUILIBRIO', organizacion: 'AUTOMATICA', favoritos: [], evitar: [], desconocidos: [] }
}
async function catalogExercises() {
  const rows: Exercise[] = []
  let page = 0, total = 0
  do {
    const result = await listExercises(new URLSearchParams({ tamano: '60', pagina: String(page++), origen: 'SISTEMA' }))
    rows.push(...result.contenido)
    total = result.total
    if (!result.contenido.length) break
  } while (rows.length < total)
  return rows
}
async function load() {
  if (opened.value && value.value || busy.value) return
  opened.value = true; busy.value = true; error.value = false
  try {
    const [profile, catalog, page] = await Promise.all([getTrainingProfile(), metadata(), catalogExercises()])
    value.value = { ...defaults(), ...profile.configuracion }
    options.value = catalog
    exerciseOptions.value = page.filter(row => row.origen === 'SISTEMA')
    const durations = Object.values(value.value.habitual)
    equalTime.value = new Set(durations).size <= 1
    usual.value = durations[0] ?? 45
    week.value = availability(value.value).key
  } catch { error.value = true }
  finally { busy.value = false }
}
function changeDay(day: string, selected: boolean, temporary = false) {
  const config = value.value!
  if (temporary) config.semanas[week.value] ??= {}
  const days = temporary ? config.semanas[week.value]! : config.habitual
  if (selected) days[day] = usual.value
  else delete days[day]
}
function selectWeek(raw: string) {
  if (!raw) return
  const day = new Date(raw + 'T12:00:00')
  day.setDate(day.getDate() - (day.getDay() + 6) % 7)
  week.value = [day.getFullYear(), String(day.getMonth()+1).padStart(2,'0'), String(day.getDate()).padStart(2,'0')].join('-')
}
async function save() {
  if (!value.value || busy.value) return
  const config = value.value
  const habitual = equalTime.value ? Object.fromEntries(Object.keys(config.habitual).map(day => [day, usual.value])) : config.habitual
  busy.value = true; error.value = false; saved.value = false
  try {
    const result = await putTrainingProfile({ ...config, habitual })
    value.value = result.configuracion
    saved.value = true
  } catch { error.value = true }
  finally { busy.value = false }
}
</script>

<template>
  <details class="flow-panel training-profile" @toggle="($event.currentTarget as HTMLDetailsElement).open && load()">
    <summary>{{ text('Perfil de entrenamiento', 'Training profile') }}</summary>
    <p v-if="busy" role="status">{{ t('ex.loading') }}</p>
    <p v-if="error" role="alert">{{ t('profile.saveError') }} <button v-if="!value" type="button" class="text-button" @click="load">{{ t('ex.retry') }}</button></p>
    <form v-if="value && options" @submit.prevent="save">
      <fieldset>
        <legend>{{ text('Experiencia y prioridades', 'Experience and priorities') }}</legend>
        <label v-for="key in ['antiguedad', 'constancia'] as const" :key="key">{{ text(labels[key][0], labels[key][1]) }}
          <select v-model="value[key]" required>
            <option value="" disabled>{{ text('Selecciona una opción', 'Select an option') }}</option>
            <option v-for="[id, es, en] in dictionaries[key]" :key="id" :value="id">{{ text(es, en) }}</option>
          </select>
        </label>
        <label>{{ text('Músculos prioritarios · vacío para desarrollo equilibrado', 'Muscle priorities · leave empty for balanced training') }}
          <select v-model="value.prioridades" multiple><option v-for="item in options.grupos" :key="item.id" :value="item.id">{{ optionName(item) }}</option></select>
        </label>
      </fieldset>
      <fieldset>
        <legend>{{ text('Disponibilidad habitual', 'Usual availability') }}</legend>
        <label><input v-model="equalTime" type="checkbox"> {{ text('Misma duración todos los días', 'Same duration every day') }}</label>
        <label v-if="equalTime">{{ text('Minutos habituales', 'Usual minutes') }} <input v-model.number="usual" type="number" min="20" max="180" required></label>
        <div v-for="(day, index) in weekdays" :key="day" class="day">
          <label><input type="checkbox" :checked="day in value.habitual" @change="changeDay(day, ($event.target as HTMLInputElement).checked)"> {{ dayName(index) }}</label>
          <label v-if="!equalTime && day in value.habitual">{{ text('Minutos', 'Minutes') }} <input v-model.number="value.habitual[day]" type="number" min="20" max="180" required></label>
        </div>
        <label><input v-model="value.flexible" type="checkbox"> {{ text('Mi disponibilidad cambia cada semana', 'My availability changes each week') }}</label>
      </fieldset>
      <fieldset v-if="value.flexible">
        <legend>{{ text('Semana flexible', 'Flexible week') }}</legend>
        <label>{{ text('Semana del lunes', 'Week starting Monday') }} <input :value="week" type="date" @change="selectWeek(($event.target as HTMLInputElement).value)"></label>
        <div v-for="(day, index) in weekdays" :key="day" class="day">
          <label><input type="checkbox" :checked="day in chosenWeek" @change="changeDay(day, ($event.target as HTMLInputElement).checked, true)"> {{ dayName(index) }}</label>
          <label v-if="day in chosenWeek">{{ text('Minutos', 'Minutes') }} <input v-model.number="chosenWeek[day]" type="number" min="20" max="180" required></label>
        </div>
      </fieldset>
      <fieldset>
        <legend>{{ text('Lugar y equipamiento', 'Location and equipment') }}</legend>
        <label>{{ text(labels.lugar[0], labels.lugar[1]) }}
          <select v-model="value.lugar" required>
            <option value="" disabled>{{ text('Selecciona una opción', 'Select an option') }}</option>
            <option v-for="[id, es, en] in dictionaries.lugar" :key="id" :value="id">{{ text(es, en) }}</option>
          </select>
        </label>
        <template v-for="place in ['casa','gimnasio'] as const" :key="place">
          <div v-if="value.lugar === 'AMBOS' || value.lugar === place.toUpperCase()" class="equipment">
            <label>{{ place === 'casa' ? text('Equipo en casa', 'Equipment at home') : text('Equipo en gimnasio','Equipment at the gym') }}
              <select v-model="value[place].ids" multiple><option v-for="item in options.equipamientos.filter(item => item.codigo !== 'OTRO')" :key="item.id" :value="item.id">{{ optionName(item) }}</option></select>
            </label>
            <label>{{ text('Otro equipamiento', 'Other equipment') }} <input v-model="value[place].otro" maxlength="160"></label>
          </div>
        </template>
      </fieldset>
      <fieldset>
        <legend>{{ text('Preferencias opcionales', 'Optional preferences') }}</legend>
        <label v-for="key in ['modalidad','variedad','organizacion'] as const" :key="key">{{ text(labels[key][0], labels[key][1]) }}
          <select v-model="value[key]"><option v-for="[id, es, en] in dictionaries[key]" :key="id" :value="id">{{ text(es, en) }}</option></select>
        </label>
        <label v-for="[key, es, en] in exerciseLists" :key="key">{{ text(es, en) }}
          <select v-model="value[key]" multiple><option v-for="exercise in exerciseOptions" :key="exercise.id" :value="exercise.id">{{ exercise.nombre }}</option></select>
        </label>
      </fieldset>
      <button type="submit" class="primary" :disabled="busy || !Object.keys(value.habitual).length">{{ t('profile.save') }}</button>
      <p v-if="saved" role="status">{{ t('profile.savedToast') }}</p>
    </form>
  </details>
</template>

<style scoped>
summary { cursor: pointer; font-weight: 650; }
form, fieldset, .equipment { display: grid; gap: .7rem; }
fieldset { margin-block: .5rem; border: 1px solid var(--line); border-radius: .65rem; min-width: 0; }
label { display: grid; gap: .25rem; }
label:has(input[type=checkbox]), .day { display: flex; align-items: center; gap: .6rem; flex-wrap: wrap; }
.day input[type=number] { width: 7rem; }
</style>
