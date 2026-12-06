<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import type { ExerciseIconCode } from '../types/exercise-icons'
const props = defineProps<{ code: ExerciseIconCode | string }>()
const { t } = useI18n()
const equipment: Record<string, string> = {
  BARRA: 'M7 32h50M12 21v22M18 17v30M46 17v30M52 21v22',
  MANCUERNAS: 'm12 40 28-28M8 32l16 16M12 28l16 16M32 8l16 16M28 12l16 16',
  POLEA: 'M16 55V9h32v46M10 55h12M42 55h12M22 16h20M32 16v25m-9 6 9-6 9 6',
  MAQUINA: 'M13 54V10h30v18M8 54h16M25 37h24v8H25zM30 45v10m16-10 7 10M43 28l10 10',
}
const muscle = computed(() => ({
  PECHO: 'M23 20q4-3 8 1v7q-7 2-9-3zm18 0q-4-3-8 1v7q7 2 9-3z',
  ESPALDA: 'M23 20q4-2 8 1l-2 15q-4-3-6-10zm18 0q-4-2-8 1l2 15q4-3 6-10z',
  HOMBROS: 'M18 24q0-6 6-7l3 2-4 7zm28 0q0-6-6-7l-3 2 4 7z',
  BICEPS: 'M20 25q4 0 3 4l-2 6q-2 2-4-1l1-6zm24 0q-4 0-3 4l2 6q2 2 4-1l-1-6z',
  TRICEPS: 'M19 24q3-1 3 3l-3 8q-2 2-3-1l1-7zm26 0q-3-1-3 3l3 8q2 2 3-1l-1-7z',
  ANTEBRAZOS: 'M17 35q3 0 2 4l-3 6q-2 1-2-2l1-6zm30 0q-3 0-2 4l3 6q2 1 2-2l-1-6z',
  CORE: 'M27 29h4v3h-4zm6 0h4v3h-4zm-6 4h4v3h-4zm6 0h4v3h-4zm-5 4h3v4h-3zm5 0h3v4h-3z',
  GLUTEOS: 'M25 38q3-2 6 0v5q-4 4-7 0zm14 0q-3-2-6 0v5q4 4 7 0z',
  CUADRICEPS: 'M25 42q4-2 5 1l-2 9q-1 3-4 1l-1-4zm14 0q-4-2-5 1l2 9q1 3 4 1l1-4z',
  ISQUIOTIBIALES: 'M25 44q2-2 4 0l-1 7q-2 4-4 1zm14 0q-2-2-4 0l1 7q2 4 4 1z',
  PANTORRILLAS: 'M23 52q4-2 5 2l-2 6q-2 1-4-2zm18 0q-4-2-5 2l2 6q2 1 4-2z',
  PIERNAS: 'M24 39h16l3 20h-8l-3-13-3 13h-8z', CORPORAL: 'M23 19h18l-3 21 5 19h-8l-3-14-3 14h-8l5-19z',
} as Record<string, string>)[props.code])
const back = computed(() => ['ESPALDA', 'TRICEPS', 'GLUTEOS', 'ISQUIOTIBIALES', 'PANTORRILLAS'].includes(props.code))
</script>
<template>
  <svg class="exercise-icon" viewBox="0 0 64 64" role="img" :aria-label="t(`final.icons.${code}`)">
    <g v-if="equipment[code]" fill="none" stroke="currentColor" stroke-width="4" stroke-linecap="round" stroke-linejoin="round"><path :d="equipment[code]" /></g>
    <template v-else-if="muscle">
      <g fill="currentColor" opacity=".18">
        <ellipse cx="32" cy="9" rx="5" ry="6" />
        <path d="M29 13h6v3l7 2q4 1 5 6l4 18-3 3-4-7-3-11-3 10 4 13 1 10h-7l-4-15-4 15h-7l1-10 4-13-3-10-3 11-4 7-3-3 4-18q1-5 5-6l7-2z" />
      </g>
      <path v-if="back" d="M32 19v17" fill="none" stroke="currentColor" opacity=".4" stroke-linecap="round" />
      <path :d="muscle" fill="currentColor" />
    </template>
    <g v-else fill="none" stroke="currentColor" stroke-width="2"><rect x="7" y="7" width="50" height="50" rx="14" /><text x="32" y="40" text-anchor="middle" fill="currentColor" stroke="none" font-size="21" font-weight="800">FT</text></g>
  </svg>
</template>
