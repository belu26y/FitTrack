<script setup lang="ts">
import { useI18n } from 'vue-i18n'
import type { SegmentInput } from '../api/training'
const model = defineModel<SegmentInput>({ required: true })
const { t } = useI18n()
</script>
<template>
  <div class="training-inputs segment-fields">
    <label>{{ t('flow.weight') }}<input v-model.number="model.carga" type="number" min="0" max="999999.99" step="0.01"></label>
    <label>{{ t('flow.unit') }}<select v-model="model.unidad"><option>KG</option><option>LB</option></select></label>
    <label>{{ t('flow.reps') }}<input v-model.number="model.repeticiones" type="number" min="1" max="1000"></label>
    <label>{{ t('flow.durationSeconds') }}<input v-model.number="model.duracion" type="number" min="1" max="86400"></label>
  </div>
</template>
