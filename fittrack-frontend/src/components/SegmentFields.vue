<script setup lang="ts">
import { vQuantity } from './quantity'
import { useI18n } from 'vue-i18n'
import type { SegmentInput } from '../api/training'
const model = defineModel<SegmentInput>({ required: true })
defineProps<{ showMissing?: boolean; showRepetitionError?: boolean }>()
const { t } = useI18n()
</script>
<template>
  <div class="training-inputs segment-fields">
    <label>{{ t('flow.weight') }}<input v-model.number="model.carga" v-quantity type="text" inputmode="decimal" min="0" max="999999.99" step="0.01" :aria-invalid="showMissing && (model.carga == null || String(model.carga) === '')"></label>
    <label>{{ t('flow.unit') }}<select v-model="model.unidad"><option>KG</option><option>LB</option></select></label>
    <label>{{ t('flow.reps') }}<input v-model.number="model.repeticiones" v-quantity="t('flow.repsRange')" type="text" inputmode="numeric" min="1" max="50" :aria-invalid="showRepetitionError || showMissing && (model.repeticiones == null || String(model.repeticiones) === '')"></label>
    <label>{{ t('flow.durationSeconds') }}<input v-model.number="model.duracion" v-quantity type="text" inputmode="numeric" min="1" max="86400"></label>
  </div>
</template>

<style scoped>
input[aria-invalid="true"] { border-color: var(--danger); }
</style>
