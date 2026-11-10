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
  PECHO: 'M22 19h20v9H22z', ESPALDA: 'm23 19 9 4 9-4-3 16H26z', HOMBROS: 'M18 19h9v7h-9zM37 19h9v7h-9z',
  BICEPS: 'm18 25 7 2-4 10-7-2zM39 27l7-2 4 10-7 2z', TRICEPS: 'm18 26 6 2-4 10-6-2zM40 28l6-2 4 10-6 2z',
  CORE: 'M27 29h10v12H27z', GLUTEOS: 'M24 36h16v9H24z', CUADRICEPS: 'm24 42 7 1-2 11-7-1zM33 43l7-1 2 11-7 1z',
  ISQUIOTIBIALES: 'm24 42 6 1-2 12-6-1zM34 43l6-1 2 12-6 1z', PANTORRILLAS: 'M22 50h7v9h-7zM35 50h7v9h-7z',
  PIERNAS: 'M24 39h16l3 20h-8l-3-13-3 13h-8z', CORPORAL: 'M23 19h18l-3 21 5 19h-8l-3-14-3 14h-8l5-19z',
} as Record<string, string>)[props.code])
</script>
<template>
  <svg class="exercise-icon" viewBox="0 0 64 64" role="img" :aria-label="t(`final.icons.${code}`)">
    <g v-if="equipment[code]" fill="none" stroke="currentColor" stroke-width="4" stroke-linecap="round" stroke-linejoin="round"><path :d="equipment[code]" /></g>
    <template v-else-if="muscle"><g fill="none" stroke="currentColor" stroke-width="2.5" opacity=".4" stroke-linecap="round"><circle cx="32" cy="9" r="5" /><path d="M24 18h16l7 20m-23-20-7 20m8-19 2 21-5 19m17-40-2 21 5 19M27 40h10" /></g><path :d="muscle" fill="currentColor" /></template>
    <g v-else fill="none" stroke="currentColor" stroke-width="2"><rect x="7" y="7" width="50" height="50" rx="14" /><text x="32" y="40" text-anchor="middle" fill="currentColor" stroke="none" font-size="21" font-weight="800">FT</text></g>
  </svg>
</template>
