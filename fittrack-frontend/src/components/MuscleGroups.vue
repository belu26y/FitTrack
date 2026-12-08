<script setup lang="ts">
import { useI18n } from 'vue-i18n'
import ExerciseIcon from './ExerciseIcon.vue'
import { automaticIcon } from '../types/exercise-icons'

defineProps<{ groups: { codigo: string | null; nombre?: string }[] }>()
const { t, te } = useI18n()
</script>

<template>
  <ul v-if="groups.length" class="muscle-groups">
    <li v-for="group in groups" :key="group.codigo ?? group.nombre">
      <ExerciseIcon v-if="group.codigo" :code="automaticIcon([group.codigo])" aria-hidden="true" />
      <span>{{ group.codigo && te('ex.options.' + group.codigo) ? t('ex.options.' + group.codigo) : group.nombre || group.codigo }}</span>
    </li>
  </ul>
</template>

<style scoped>
.muscle-groups { padding: 0; display: flex; flex-wrap: wrap; gap: .5rem 1rem; list-style: none; }
.muscle-groups li { display: flex; align-items: center; gap: .4rem; }
.muscle-groups .exercise-icon { width: 2.5rem; height: 2.5rem; flex: none; color: var(--accent); }
</style>
