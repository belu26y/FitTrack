<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { getConstancy, getPersonalRecords, getSessionSummary, summaryPath, type Constancy, type ConstancyDay, type PersonalRecord } from '../api/training'

const props = defineProps<{ group: string; exercise: number; start?: string; end?: string }>()
const { t, locale } = useI18n()
const calendarOpen = ref(false), recordsOpen = ref(false)
const month = ref(''), currentMonth = ref(''), firstMonth = ref('')
const calendar = ref<Constancy>(), calendarError = ref(false)
const selected = ref<ConstancyDay>(), muscles = ref<string[]>(), detailError = ref(false)
const records = ref<PersonalRecord[]>(), recordsError = ref(false), recordType = ref('')
const photos = ref(['', '']), photoErrors = ref([false, false])
const date = (value: string, options: Intl.DateTimeFormatOptions = { dateStyle: 'medium' }) =>
  new Intl.DateTimeFormat(locale.value, { ...options, timeZone: 'UTC' }).format(new Date(value + 'T00:00:00Z'))
const numeric = (value: number) => value.toLocaleString(locale.value, { maximumFractionDigits: 2 })
const offset = computed(() => calendar.value?.dias[0]
  ? (new Date(calendar.value.dias[0].fecha + 'T00:00:00Z').getUTCDay() + 6) % 7 : 0)
const filteredRecords = computed(() => records.value?.filter(record =>
  (!props.start || record.fecha >= props.start) && (!props.end || record.fecha <= props.end)
  && (!props.exercise || props.exercise === record.ejercicio)
  && (!props.group || (record.codigosGrupos ?? record.codigoMusculo)?.split(',').includes(props.group))
  && (!recordType.value || record.tipo === recordType.value)))

watch([calendarOpen, month], async ([open, value], _, cleanup) => {
  if (!open) return
  let active = true
  cleanup(() => { active = false })
  selected.value = undefined
  calendar.value = undefined
  calendarError.value = false
  try {
    const result = await getConstancy(value)
    if (!active) return
    calendar.value = result
    currentMonth.value = result.hoy.slice(0, 7)
    firstMonth.value = result.desde.slice(0, 7)
  } catch { if (active) calendarError.value = true }
})

watch(selected, async (day, _, cleanup) => {
  let active = true
  cleanup(() => { active = false })
  muscles.value = undefined
  detailError.value = false
  if (!day?.sesion) return
  try {
    const session = await getSessionSummary(String(day.sesion))
    if (active) muscles.value = session.resumen?.grupos.map(item => item.nombre) ?? []
  } catch { if (active) detailError.value = true }
})

watch(recordsOpen, async open => {
  if (!open || records.value) return
  recordsError.value = false
  try { records.value = await getPersonalRecords() }
  catch { recordsError.value = true }
})

function selectPhoto(index: number, event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  photoErrors.value[index] = !['image/jpeg', 'image/png', 'image/webp'].includes(file.type) || file.size > 15 * 1024 * 1024
  input.value = ''
  if (photoErrors.value[index]) return
  removePhoto(index)
  photos.value[index] = URL.createObjectURL(file)
}
function removePhoto(index: number) {
  if (photos.value[index]) URL.revokeObjectURL(photos.value[index])
  photos.value[index] = ''
}
onBeforeUnmount(() => photos.value.forEach(url => { if (url) URL.revokeObjectURL(url) }))
</script>

<template>
  <details class="flow-panel" @toggle="calendarOpen = ($event.target as HTMLDetailsElement).open">
    <summary>{{ t('analysisHub.calendar') }}</summary>
    <label>{{ t('analysisHub.month') }}
      <input :value="month || currentMonth" :min="firstMonth" :max="currentMonth" type="month"
        @change="month = ($event.target as HTMLInputElement).value">
    </label>
    <p v-if="calendarError" role="alert">{{ t('flow.loadError') }}</p>
    <p v-else-if="calendarOpen && !calendar" role="status">{{ t('ex.loading') }}</p>
    <template v-else-if="calendar">
      <p>{{ t('analysisHub.streak', { current: calendar.actual, best: calendar.mejor }) }}</p>
      <div class="calendar">
        <span v-for="i in 7" :key="i">{{ date('2024-01-0' + i, { weekday: 'short' }) }}</span>
        <span v-for="i in offset" :key="'blank-' + i" aria-hidden="true" />
        <button v-for="day in calendar.dias" :key="day.fecha" type="button" class="secondary"
          :data-state="day.estado" :aria-pressed="selected?.fecha === day.fecha"
          :aria-label="date(day.fecha) + ' · ' + t('analysisHub.states.' + day.estado)"
          :title="t('analysisHub.states.' + day.estado)" @click="selected = day">{{ Number(day.fecha.slice(-2)) }}</button>
      </div>
      <ul class="legend">
        <li v-for="state in ['COMPLETADO', 'DESCANSO', 'INCUMPLIDO', 'PENDIENTE', 'SIN_REGISTRO', 'FUTURO']" :key="state">
          <span :data-state="state" aria-hidden="true">■</span> {{ t('analysisHub.states.' + state) }}
        </li>
      </ul>
      <div v-if="selected" aria-live="polite">
        <p>{{ date(selected.fecha) }} · {{ t('analysisHub.states.' + selected.estado) }}</p>
        <RouterLink v-if="selected.sesion" :to="summaryPath({ id: selected.sesion, estado: 'COMPLETADO' })">{{ selected.rutina || t('flow.history') }}</RouterLink>
        <p v-else-if="selected.rutina">{{ selected.rutina }}</p>
        <p v-if="muscles?.length">{{ muscles.join(' · ') }}</p>
        <p v-else-if="selected.gruposProgramados">{{ selected.gruposProgramados.split(',').map(code => t('ex.options.' + code)).join(' · ') }}</p>
        <p v-if="detailError" role="alert">{{ t('flow.loadError') }}</p>
      </div>
    </template>
  </details>
  <details class="flow-panel" @toggle="recordsOpen = ($event.target as HTMLDetailsElement).open">
    <summary>{{ t('analysisHub.records') }}</summary>
    <label>{{ t('analysisHub.recordType') }}
      <select v-model="recordType">
        <option value="">{{ t('analysisHub.allTypes') }}</option>
        <option v-for="type in ['CARGA', 'REPETICIONES', 'VOLUMEN']" :key="type" :value="type">{{ t('analysisHub.types.' + type) }}</option>
      </select>
    </label>
    <p>{{ t('analysisHub.recordFilters') }}</p>
    <p v-if="recordsError" role="alert">{{ t('flow.loadError') }}</p>
    <p v-else-if="recordsOpen && !records" role="status">{{ t('ex.loading') }}</p>
    <p v-else-if="filteredRecords && !filteredRecords.length">{{ t('analysisHub.empty') }}</p>
    <ul v-else>
      <li v-for="record in filteredRecords" :key="[record.sesion, record.ejercicio, record.tipo, record.mismaCarga].join('-')">
        <RouterLink :to="summaryPath({ id: record.sesion, estado: 'COMPLETADO' })">{{ record.nombre }}</RouterLink>
        · {{ date(record.fecha) }} · {{ t('analysisHub.types.' + record.tipo) }}
        · {{ numeric(record.valor) }} {{ record.tipo === 'CARGA' ? 'kg' : record.tipo === 'VOLUMEN' ? 'kg·rep' : t('dashboardProgress.reps') }}
        <template v-if="record.mismaCarga != null"> · {{ numeric(record.mismaCarga) }} kg</template>
        <template v-if="record.anterior != null"> · {{ t('analysisHub.previousRecord', { value: numeric(record.anterior) }) }}</template>
        <template v-if="record.musculos"> · {{ record.musculos }}</template>
      </li>
    </ul>
  </details>
  <details class="flow-panel">
    <summary>{{ t('analysisHub.photos') }}</summary>
    <p>{{ t('analysisHub.localPhotos') }}</p>
    <div class="photos">
      <div v-for="(slot, index) in ['firstPhoto', 'secondPhoto']" :key="slot">
        <label>{{ t('analysisHub.' + slot) }} <input type="file" accept="image/jpeg,image/png,image/webp" @change="selectPhoto(index, $event)"></label>
        <p v-if="photoErrors[index]" role="alert">{{ t('analysisHub.invalidPhoto') }}</p>
        <template v-if="photos[index]">
          <img :src="photos[index]" :alt="t('analysisHub.' + slot)" @error="photoErrors[index] = true; removePhoto(index)">
          <button class="secondary" type="button" @click="removePhoto(index)">{{ t('analysisHub.removePhoto') }}</button>
        </template>
      </div>
    </div>
  </details>
</template>

<style scoped>
summary { cursor: pointer; font-weight: 650; }
details[open] > summary { margin-bottom: .8rem; }
.calendar { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); gap: .3rem; max-width: 34rem; text-align: center; }
.calendar button { min-width: 0; padding: .45rem 0; border-top: .24rem solid var(--state-color, var(--line)); }
.calendar button[aria-pressed="true"] { outline: 2px solid var(--accent); }
[data-state="COMPLETADO"] { --state-color: #60bb76; }
[data-state="DESCANSO"] { --state-color: #73a5e1; }
[data-state="INCUMPLIDO"] { --state-color: #ee846d; }
[data-state="PENDIENTE"] { --state-color: #e6b55c; }
[data-state="SIN_REGISTRO"] { --state-color: #8d929c; }
.legend { display: flex; flex-wrap: wrap; gap: .4rem 1rem; list-style: none; padding: 0; }
.legend span { color: var(--state-color, var(--line)); }
.photos { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: .75rem; }
.photos input { width: 100%; }
.photos img { display: block; width: 100%; height: min(45vw, 24rem); object-fit: contain; }
</style>
