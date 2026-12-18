<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '../stores/auth'

type State = 'REVISADO' | 'ACEPTADO' | 'EXCLUIDO'
type Priority = 'ALTA' | 'MEDIA' | 'BAJA'
interface Experience {
  id_sesion: number; id_recomendado: number; recomendada_en: string; ejercicio: string
  modelo: string | null; dataset: string | null; objetivo: string | null; nivel: string | null
  ejecucion: string; valor: string | null; estrellas: number | null; revision: string; etiquetable: boolean
  prioridad: Priority | null; dosis_original: string; dosis_planificada: string | null
  series_registradas: number | null; conservado_al_guardar: boolean
}
const { locale, t, te } = useI18n()
const auth = useAuthStore()
const text = (es: string, en: string) => locale.value.startsWith('en') ? en : es
const base = '/api/v1/admin/experiencias-ia'
const rows = ref<Experience[]>([])
const page = ref(0), loading = ref(false), error = ref(false)
const target = ref<Experience>(), state = ref<State>('REVISADO'), priority = ref<Priority>('MEDIA')
const foundations = { ALTA: 'COMPATIBILIDAD_DIRECTA', MEDIA: 'COMPATIBILIDAD_CON_AJUSTES', BAJA: 'COMPATIBILIDAD_LIMITADA' }
const states = {
  PENDIENTE: ['Pendiente', 'Pending'], REVISADO: ['Revisado', 'Reviewed'],
  ACEPTADO: ['Aceptado para dataset', 'Accepted for dataset'], EXCLUIDO: ['Excluido', 'Excluded'],
}
const execution = {
  REALIZADO: ['Realizado', 'Completed exercise'], NO_PLANIFICADO: ['Ausente del plan de sesión', 'Missing from session plan'],
  SUSTITUIDO: ['Sustituido durante la sesión', 'Replaced during the session'],
  SIN_SERIES: ['Sin series registradas', 'No recorded sets'], AMBIGUO: ['Vínculo ambiguo', 'Ambiguous link'],
}
const perception = {
  FACIL: ['Demasiado fácil', 'Too easy'], ADECUADO: ['Adecuado para mí', 'Right for me'],
  DIFICIL: ['Demasiado difícil', 'Too difficult'], INCOMODO: ['No me resultó cómodo', 'Not comfortable'],
}
function label(source: Record<string, string[]>, value: string | null) {
  const pair = value && source[value]
  return pair ? text(pair[0]!, pair[1]!) : '—'
}
function translated(prefix: string, value: string | null) {
  return value && te(prefix + value) ? t(prefix + value) : value || '—'
}
async function load(next = page.value) {
  loading.value = true; error.value = false
  try {
    rows.value = await auth.authorized<Experience[]>(base + '?pagina=' + next)
    page.value = next
  } catch { error.value = true }
  finally { loading.value = false }
}
function open(row: Experience) {
  target.value = row
  state.value = row.revision === 'PENDIENTE' || !row.etiquetable ? 'REVISADO' : row.revision as State
  priority.value = row.prioridad ?? 'MEDIA'
}
async function save() {
  const row = target.value
  if (!row) return
  loading.value = true; error.value = false
  try {
    await auth.authorized(base + '/' + row.id_sesion + '/' + row.id_recomendado, {
      method: 'PUT', body: JSON.stringify({ estado: state.value, prioridad: state.value === 'ACEPTADO' ? priority.value : null,
        fundamento: state.value === 'ACEPTADO' ? foundations[priority.value] : 'EVIDENCIA_INSUFICIENTE' }),
    })
    target.value = undefined
    await load()
  } catch { error.value = true }
  finally { loading.value = false }
}
onMounted(() => void load())
</script>

<template>
  <section class="flow-panel">
    <h2>{{ text('Retroalimentación de IA', 'AI feedback') }}</h2>
    <p>{{ text('Experiencias con permiso vigente. La opinión de la persona y la etiqueta revisada son datos distintos.',
      'Experiences with current permission. User feedback and reviewed labels are separate records.') }}</p>
    <p v-if="error" role="alert">{{ t('flow.loadError') }}</p>
    <p v-if="loading" role="status">{{ t('ex.loading') }}</p>
    <p v-else-if="!rows.length">{{ text('Sin experiencias autorizadas en esta página.', 'No authorized experiences on this page.') }}</p>
    <article v-for="row in rows" :key="row.id_sesion + ':' + row.id_recomendado">
      <h3>{{ row.ejercicio }} · {{ label(states, row.revision) }}</h3>
      <p>{{ new Date(row.recomendada_en).toLocaleDateString(locale) }} ·
        {{ translated('profile.goals.', row.objetivo) }} · {{ translated('ex.levels.', row.nivel) }}</p>
      <p>{{ label(execution, row.ejecucion) }} · {{ text('Series registradas', 'Recorded sets') }}: {{ row.series_registradas ?? '—' }} ·
        {{ row.estrellas ?? '—' }}/5 · {{ label(perception, row.valor) }}</p>
      <p v-if="!row.conservado_al_guardar">{{ text('No se conservó al guardar la propuesta.', 'It was not retained when the proposal was saved.') }}</p>
      <p v-if="row.dosis_planificada && row.dosis_original !== row.dosis_planificada">
        {{ text('Dosis (series, reps mín., reps máx., descanso):', 'Dose (sets, min reps, max reps, rest):') }}
        {{ row.dosis_original }} → {{ row.dosis_planificada }}
      </p>
      <p><small>{{ text('Versión de modelo', 'Model version') }}:
        <code :title="row.modelo || undefined">{{ row.modelo?.slice(0, 12) || '—' }}</code></small></p>
      <button type="button" class="secondary" :disabled="loading" @click="open(row)">{{ text('Revisar', 'Review') }}</button>
      <form v-if="target === row" class="flow-panel" @submit.prevent="save">
        <label>{{ text('Estado', 'Status') }}
          <select v-model="state" :disabled="loading">
            <option value="REVISADO">{{ label(states, 'REVISADO') }}</option>
            <option v-if="row.etiquetable" value="ACEPTADO">{{ label(states, 'ACEPTADO') }}</option>
            <option value="EXCLUIDO">{{ label(states, 'EXCLUIDO') }}</option>
          </select>
        </label>
        <label v-if="state === 'ACEPTADO'">{{ text('Prioridad y fundamento de la rúbrica', 'Priority and rubric basis') }}
          <select v-model="priority" :disabled="loading">
            <option value="ALTA">{{ text('Alta · compatibilidad directa', 'High · direct compatibility') }}</option>
            <option value="MEDIA">{{ text('Media · compatibilidad con ajustes', 'Medium · compatible with adjustments') }}</option>
            <option value="BAJA">{{ text('Baja · compatibilidad limitada', 'Low · limited compatibility') }}</option>
          </select>
        </label>
        <button class="primary" type="submit" :disabled="loading">{{ text('Guardar revisión', 'Save review') }}</button>
        <button class="secondary" type="button" :disabled="loading" @click="target = undefined">{{ t('ex.cancel') }}</button>
      </form>
    </article>
    <button type="button" class="secondary" :disabled="loading || page === 0" @click="load(page - 1)">{{ text('Anterior', 'Previous') }}</button>
    <button type="button" class="secondary" :disabled="loading || rows.length < 30" @click="load(page + 1)">{{ text('Siguiente', 'Next') }}</button>
  </section>
</template>
