<script setup lang="ts">
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '../stores/auth'
import { metadata, type Metadata } from '../api/exercises'

type Experience = 'NO_PROBADO' | 'PUEDO' | 'VARIANTE'
type Fit = 'COMPATIBLE' | 'INCOMPATIBLE' | 'DESCONOCIDO'
type Entry = { idEjercicio: number; experiencia: Experience | null; evitar: boolean
  equipo: { idEquipamiento: number; identificacion: string; ajuste: Fit } | null
  declaradoEn?: string; procedencia?: string }
type Catalog = { id: number; nombre: string; nombreEn: string | null; equipos: number[] }
type Evaluation = { ejercicios: Entry[]; catalogo: Catalog[] }
const route = '/api/v1/perfil/web/evaluacion'
const { t, te, locale } = useI18n()
const auth = useAuthStore()
const data = ref<Evaluation>()
const equipment = ref<Metadata['equipamientos']>([])
const busy = ref(false), message = ref(''), selected = ref(0)
const names = (id: number) => {
  const item = data.value?.catalogo.find(e => e.id === id)
  return item ? (locale.value === 'en' ? item.nombreEn || item.nombre : item.nombre) : '#' + id
}
const allowed = (id: number) => equipment.value.filter(e => data.value?.catalogo.find(c => c.id === id)?.equipos.includes(e.id))
async function load() {
  if (data.value || busy.value) return
  busy.value = true; message.value = ''
  try {
    const [stored, catalog] = await Promise.all([auth.authorized<Evaluation>(route), metadata()])
    data.value = stored; equipment.value = catalog.equipamientos
  } catch { message.value = 'loadError' } finally { busy.value = false }
}
function add() {
  if (!data.value || !selected.value || data.value.ejercicios.some(e => e.idEjercicio === selected.value)) return
  data.value.ejercicios.push({ idEjercicio: selected.value, experiencia: null, evitar: false, equipo: null })
  selected.value = 0; message.value = ''
}
function setEquipment(entry: Entry, event: Event) {
  const id = Number((event.target as HTMLSelectElement).value)
  entry.equipo = id ? { idEquipamiento: id, identificacion: '', ajuste: 'DESCONOCIDO' } : null
}
async function save() {
  if (!data.value || busy.value) return
  busy.value = true; message.value = ''
  try {
    data.value = await auth.authorized<Evaluation>(route, { method: 'PUT',
      body: JSON.stringify({ ejercicios: data.value.ejercicios.map(({ idEjercicio, experiencia, evitar, equipo }) => ({ idEjercicio, experiencia, evitar, equipo })) }),
    })
    message.value = 'savedToast'
  } catch { message.value = 'saveError' } finally { busy.value = false }
}
</script>

<template>
  <details class="training-assessment" @toggle="($event.target as HTMLDetailsElement).open && load()">
    <summary>{{ t('assessment.title') }}</summary>
    <p>{{ t('assessment.help') }}</p>
    <p>{{ t('assessment.preferences') }}</p>
    <form v-if="data" @submit.prevent="save">
      <fieldset :disabled="busy">
        <legend>{{ t('assessment.declarations') }}</legend>
        <label for="assessment-exercise">{{ t('assessment.exercise') }}</label>
        <div class="assessment-add">
          <select id="assessment-exercise" v-model.number="selected">
            <option :value="0">
              {{ t('profile.choose') }}
            </option>
            <option v-for="item in data.catalogo" :key="item.id" :value="item.id" :disabled="data.ejercicios.some(e => e.idEjercicio === item.id)">
              {{ names(item.id) }}
            </option>
          </select>
          <button type="button" class="secondary" :disabled="!selected || data.ejercicios.length >= 150" @click="add">
            {{ t('flow.add') }}
          </button>
        </div>
        <p v-if="!data.ejercicios.length">
          {{ t('assessment.empty') }}
        </p>
        <fieldset v-for="entry in data.ejercicios" :key="entry.idEjercicio" class="assessment-entry">
          <legend>{{ names(entry.idEjercicio) }}</legend>
          <label>{{ t('assessment.experience') }}
            <select v-model="entry.experiencia" class="assessment-experience">
              <option :value="null">{{ t('assessment.unknown') }}</option>
              <option v-for="value in (['NO_PROBADO','PUEDO','VARIANTE'] as const)" :key="value" :value="value">{{ t('assessment.' + value) }}</option>
            </select>
          </label>
          <p v-if="entry.experiencia === 'VARIANTE'">
            {{ t('assessment.variantHelp') }}
          </p>
          <label class="assessment-check"><input v-model="entry.evitar" type="checkbox" class="assessment-avoid"> {{ t('assessment.avoid') }}</label>
          <label>{{ t('assessment.device') }}
            <select class="assessment-device" :value="entry.equipo?.idEquipamiento ?? 0" @change="setEquipment(entry, $event)">
              <option :value="0">{{ t('assessment.noDevice') }}</option>
              <option v-for="item in allowed(entry.idEjercicio)" :key="item.id" :value="item.id">{{ item.codigo && te('ex.options.' + item.codigo) ? t('ex.options.' + item.codigo) : item.nombre }}</option>
            </select>
          </label>
          <template v-if="entry.equipo">
            <label>{{ t('assessment.identity') }}<input v-model="entry.equipo.identificacion" class="assessment-identity" required maxlength="100" :placeholder="t('assessment.identityExample')"></label>
            <label>{{ t('assessment.fit') }}
              <select v-model="entry.equipo.ajuste" class="assessment-fit">
                <option v-for="value in (['DESCONOCIDO','COMPATIBLE','INCOMPATIBLE'] as const)" :key="value" :value="value">{{ t('assessment.' + value) }}</option>
              </select>
            </label>
            <p>{{ t('assessment.deviceHelp') }}</p>
          </template>
          <p v-if="entry.declaradoEn">
            {{ t('assessment.source') }} · {{ new Date(entry.declaradoEn).toLocaleDateString(locale) }}
          </p>
          <button type="button" class="secondary" :aria-label="t('assessment.remove') + ': ' + names(entry.idEjercicio)" @click="data.ejercicios = data.ejercicios.filter(e => e !== entry); message = ''">
            {{ t('assessment.remove') }}
          </button>
        </fieldset>
        <button type="submit" class="primary">
          {{ t('assessment.save') }}
        </button>
      </fieldset>
    </form>
    <button v-else-if="message === 'loadError'" class="secondary" type="button" @click="load">
      {{ t('profile.retry') }}
    </button>
    <p v-if="busy" role="status">
      {{ t('ex.loading') }}
    </p>
    <p v-if="message" :role="message.endsWith('Error') ? 'alert' : 'status'">
      {{ t('profile.' + message) }}
    </p>
  </details>
</template>

<style scoped>
.training-assessment { margin-block: 1.25rem; padding: 1rem; background: var(--surface); border: 1px solid var(--line); border-radius: 1rem; }
summary { cursor: pointer; font-weight: 700; padding-block: .5rem; }
fieldset { min-width: 0; margin-block: 1rem; }
.assessment-entry { border-radius: .7rem; padding: 1rem; }
label { display: grid; gap: .4rem; margin-block: .8rem; }
select, input { min-width: 0; max-width: 100%; }
.assessment-add { display: flex; flex-wrap: wrap; gap: .5rem; }
.assessment-add select { flex: 1 1 200px; }
.assessment-check { display: flex; align-items: center; min-height: 44px; }
.assessment-check input { width: 1.25rem; height: 1.25rem; min-height: 0; margin: 0; flex: 0 0 auto; }
</style>
