<script setup lang="ts">
import { computed } from 'vue'
import ExerciseIcon from './ExerciseIcon.vue'
import ExerciseImage from './ExerciseImage.vue'
import { localImage, type Media, type Option } from '../api/exercises'
import { automaticIcon } from '../types/exercise-icons'
const props = defineProps<{ exercise: { nombre: string; icono?: string; iconoElegido?: string | null; principales?: Option[]; equipamientos?: Option[]; multimedia?: Media[] } }>()
const icon = computed(() => props.exercise.iconoElegido || props.exercise.icono || automaticIcon(props.exercise.principales?.map(p => p.codigo), props.exercise.equipamientos?.map(p => p.codigo)))
const image = computed(() => props.exercise.multimedia?.find(m => localImage(m.recursoUrl)))
</script>
<template>
  <div class="exercise-visual">
    <ExerciseIcon :code="icon" /><ExerciseImage v-if="image" :key="image.recursoUrl" :src="image.recursoUrl" :alt="exercise.nombre" />
  </div>
</template>
