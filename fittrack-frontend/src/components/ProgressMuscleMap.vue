<script setup lang="ts">
import { useI18n } from 'vue-i18n'

defineProps<{ activity: { codigo: string; realizados: number }[]; compact?: boolean }>()
const selected = defineModel<string>({ required: true })
const { t } = useI18n()
const silhouette = 'M60 9a10 13 0 1 0 0 26a10 13 0 1 0 0-26 M54 34l-1 7l-17 5l-9 12l-6 41l-9 28l7 3l15-26l7-27l2 27l-4 22l5 40l-1 37l-5 12h16l4-48l2-31l2 31l4 48h16l-5-12l-1-37l5-40l-4-22l2-27l7 27l15 26l7-3l-9-28l-6-41l-9-12l-17-5l-1-7z'
const shared = [
  ['HOMBROS', 'M35 49l13-4l-7 16l-10 4z'],
  ['ANTEBRAZOS', 'M24 97l9 3l-12 25l-5-2z'],
  ['PANTORRILLAS', 'M45 169l11-2l-4 32l-6 4z'],
  ['ABDUCTORES', 'M44 106l5 5l-3 22l-4-8z'],
]
const views = {
  front: [...shared,
    ['PECHO', 'M50 45l8 2v19l-15-4z'], ['BICEPS', 'M31 68l9-5l-6 33l-9-3z'],
    ['CORE', 'M45 66l13 4v38l-11-5z'], ['CUADRICEPS', 'M49 116l7 7l-4 39l-7 1z'],
    ['ADUCTORES', 'M57 126l2 8l-3 29h-2z'],
  ],
  back: [...shared,
    ['ESPALDA', 'M50 45l8 2v59l-11-7l-4-35z'], ['TRICEPS', 'M31 68l9-5l-6 33l-9-3z'],
    ['GLUTEOS', 'M50 106l8 6v13l-11-2z'], ['ISQUIOTIBIALES', 'M46 127l11 3l-3 32l-8 1z'],
  ],
}
const groups = [...new Set(Object.values(views).flat().map(([code]) => code))]
function toggle(code: string) { selected.value = selected.value === code ? '' : code }
</script>

<template>
  <div class="anatomy">
    <figure v-for="(regions, side) in views" :key="side">
      <figcaption>{{ t('analysisHub.' + side) }}</figcaption>
      <svg viewBox="0 0 120 222" :aria-label="t('analysisHub.' + side)">
        <path :d="silhouette" class="body" />
        <g v-for="[code, shape] in regions" :key="code" role="button" :tabindex="!compact || activity.some(item => item.codigo === code) ? 0 : -1"
           :aria-label="t('ex.options.' + code)" :aria-pressed="selected === code"
           :class="{ active: selected === code, trained: activity.some(item => item.codigo === code && item.realizados > 0) }"
           @click="(!compact || activity.some(item => item.codigo === code)) && toggle(code)" @keydown.enter.prevent="toggle(code)" @keydown.space.prevent="toggle(code)">
          <title>{{ t('ex.options.' + code) }}</title>
          <path :d="shape" /><path :d="shape" transform="translate(120 0) scale(-1 1)" />
        </g>
      </svg>
    </figure>
  </div>
  <div v-if="!compact" class="groups" role="group" :aria-label="t('analysisHub.map')">
    <button type="button" :class="selected ? 'secondary' : 'primary'" :aria-pressed="!selected" @click="selected = ''">{{ t('analysisHub.allGroups') }}</button>
    <button v-for="code in groups" :key="code" type="button" :class="selected === code ? 'primary' : 'secondary'"
      :aria-pressed="selected === code" @click="toggle(code)">{{ t('ex.options.' + code) }}</button>
  </div>
</template>

<style scoped>
.anatomy { display: flex; justify-content: center; gap: clamp(.5rem, 5vw, 3rem); }
figure { width: min(42%, 10rem); margin: 0; text-align: center; }
svg { width: 100%; }
.body { fill: var(--line); }
g { fill: var(--muted); cursor: pointer; }
g.trained { fill: var(--accent); opacity: .75; }
g.active, g:hover, g:focus-visible { fill: var(--accent); opacity: 1; stroke: currentColor; stroke-width: 1.5; }
.groups { display: flex; flex-wrap: wrap; gap: .4rem; }
</style>
