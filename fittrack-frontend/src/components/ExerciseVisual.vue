<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import ExerciseIcon from './ExerciseIcon.vue'
import ExerciseImage from './ExerciseImage.vue'
import { localImage, type Media, type Option } from '../api/exercises'
import { automaticIcon } from '../types/exercise-icons'
const props = defineProps<{ exercise: { nombre: string; icono?: string; iconoElegido?: string | null; principales?: Option[]; secundarios?: Option[]; equipamientos?: Option[]; multimedia?: Media[] } }>()
const { t } = useI18n()
const icon = computed(() => props.exercise.iconoElegido || (props.exercise.principales?.length
  ? automaticIcon(props.exercise.principales.map(p => p.codigo), props.exercise.equipamientos?.map(p => p.codigo))
  : props.exercise.icono || automaticIcon([], props.exercise.equipamientos?.map(p => p.codigo))))
const image = computed(() => props.exercise.multimedia?.find(m => localImage(m.recursoUrl)))
</script>
<template>
  <div class="exercise-visual">
    <ExerciseIcon :code="icon" /><ExerciseImage v-if="image" :key="image.recursoUrl" :src="image.recursoUrl" :alt="exercise.nombre" />
    <div v-if="exercise.secundarios?.length" class="secondary-muscles" :aria-label="t('ex.secondary')">
      <ExerciseIcon v-for="group in exercise.secundarios" :key="group.id" :code="automaticIcon([group.codigo])" />
    </div>
  </div>
</template>

<style scoped>
.secondary-muscles { display: flex; flex-wrap: wrap; justify-content: center; gap: 3px; }
.secondary-muscles .exercise-icon { width: 28px; height: 28px; color: var(--muted); }
</style>
