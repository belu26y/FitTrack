<script setup lang="ts">
import { useI18n } from 'vue-i18n'
import type { SegmentInput, SessionExercise } from '../api/training'

defineProps<{ exercise: SessionExercise }>()
const { t, locale } = useI18n()
function metrics(set: SegmentInput) {
  const number = (value: number) => value.toLocaleString(locale.value, { maximumFractionDigits: 2 })
  return [
    set.carga == null ? '' : [number(set.carga), set.unidad].filter(Boolean).join(' '),
    set.repeticiones == null ? '' : `${t('flow.reps')}: ${number(set.repeticiones)}`,
    set.duracion == null ? '' : t('flow.recordedDuration', { seconds: number(set.duracion) }),
  ].filter(Boolean).join(' · ')
}
</script>

<template>
  <ol class="summary-sets">
    <li v-for="set in exercise.registros" :key="set.numero">
      <strong>{{ t('flow.setNumber', { number: set.numero }) }}</strong>
      <span v-if="metrics(set)"> · {{ metrics(set) }}</span>
      <ol v-if="set.segmentos?.length">
        <li v-for="(drop, index) in set.segmentos" :key="index">
          {{ t('round.dropNumber', { number: index + 1 }) }}<span v-if="metrics(drop)"> · {{ metrics(drop) }}</span>
        </li>
      </ol>
    </li>
  </ol>
</template>
