<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import type { HistoricalComparison, HistoricalMetric } from '../api/training'
import MetricChart from './MetricChart.vue'

const props = defineProps<{ comparison: HistoricalComparison; exercise: string; groups: string[] }>()
const { t, locale } = useI18n()
const selected = ref<HistoricalMetric>()
watch(() => props.comparison, comparison => {
  selected.value = (comparison.medidas.find(item => item.diferencia != null) ?? comparison.medidas[0])?.metrica
}, { immediate: true })
const measure = computed(() => props.comparison.medidas.find(item => item.metrica === selected.value))
const fields = { CARGA: 'carga', REPETICIONES: 'repeticiones', VOLUMEN: 'volumen', DURACION: 'duracion' } as const
const units = { CARGA: 'kg', REPETICIONES: 'reps', VOLUMEN: 'kg·rep', DURACION: 's' } as const
const points = computed(() => {
  const { inicial, actual, registros } = props.comparison
  if (!inicial) return []
  const entries = [{ key: registros === 1 ? 'available' : 'initial', point: inicial }]
  if (registros > 1 && actual) entries.push({ key: 'current', point: actual })
  return entries.map(({ key, point }) => ({
    key, point, value: measure.value ? point[fields[measure.value.metrica]] : null,
    date: new Intl.DateTimeFormat(locale.value, { dateStyle: 'medium', timeZone: 'UTC' })
      .format(new Date(point.fecha + 'T00:00:00Z')),
  }))
})
const metricName = computed(() => measure.value ? t('historicExercise.metrics.' + measure.value.metrica) : '')
const unit = computed(() => measure.value ? units[measure.value.metrica] : '')
function format(value: number | null | undefined, signed = false) {
  return value == null ? '—' : value.toLocaleString(locale.value, {
    maximumFractionDigits: 2, signDisplay: signed ? 'exceptZero' : 'auto',
  })
}
</script>

<template>
  <div class="historical-comparison">
    <h3>{{ t('historicExercise.title') }}</h3>
    <p v-if="groups.length">{{ groups.join(' · ') }}</p>
    <p v-if="!comparison.registros">{{ t('historicExercise.empty') }}</p>
    <template v-else>
      <label v-if="comparison.medidas.length">
        {{ t('historicExercise.metric') }}
        <select v-model="selected">
          <option v-for="item in comparison.medidas" :key="item.metrica" :value="item.metrica">
            {{ t('historicExercise.metrics.' + item.metrica) }}
          </option>
        </select>
      </label>
      <dl class="historical-points">
        <div v-for="item in points" :key="item.key">
          <dt>{{ t('historicExercise.' + item.key) }} · {{ item.date }}</dt>
          <dd v-if="measure">{{ item.value == null ? '—' : format(item.value) + ' ' + unit }}</dd>
          <dd>{{ t('historicExercise.dose', { sets: format(item.point.series), reps: format(item.point.repeticiones) }) }}</dd>
        </div>
      </dl>
      <p>{{ t('historicExercise.count', { observed: comparison.registros, used: points.length }) }}</p>
      <p v-if="!measure">{{ t('historicExercise.noMetric') }}</p>
      <template v-else>
        <p v-if="measure.diferencia != null">
          {{ t('historicExercise.change', { value: format(measure.diferencia, true) + ' ' + unit }) }}
          <span v-if="measure.porcentaje != null">({{ format(measure.porcentaje, true) }} %)</span>
        </p>
        <p>{{ t('historicExercise.states.' + measure.estado, {
          exercise, metric: metricName, before: format(points[0]?.value) + ' ' + unit,
          after: format(points[1]?.value) + ' ' + unit,
        }) }}</p>
        <p v-if="measure.diferencia != null">{{ t('historicExercise.caution') }}</p>
        <MetricChart v-if="measure.diferencia != null && points.every(item => item.value != null)" type="bar"
          :title="metricName" :unit="unit" :labels="points.map(item => item.date)" :values="points.map(item => item.value!)" />
      </template>
    </template>
  </div>
</template>

<style scoped>
.historical-comparison { padding-block: .5rem; }
.historical-points { display: flex; flex-wrap: wrap; gap: .75rem 2rem; }
.historical-points dt { font-weight: 600; }
.historical-points dd { margin-inline-start: 0; }
</style>
