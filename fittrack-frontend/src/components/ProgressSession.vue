<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { getSessionSummary, type DashboardSession, type Session } from '../api/training'
import MuscleGroups from './MuscleGroups.vue'
import RecordedSets from './RecordedSets.vue'

const props = defineProps<{ entry: DashboardSession; date: string; expanded?: boolean; exercise?: number }>()
const { t } = useI18n()
const session = ref<Session>(), failed = ref(false), pending = ref(false)
const exercises = computed(() => session.value?.ejercicios.filter(e =>
  e.registros.length && (!props.exercise || e.realizado === props.exercise)) ?? [])
async function load() {
  if (session.value || pending.value) return
  pending.value = true
  failed.value = false
  try {
    const result = await getSessionSummary(String(props.entry.id))
    if (result.estado === 'COMPLETADO') session.value = result
    else failed.value = true
  } catch { failed.value = true }
  finally { pending.value = false }
}
onMounted(() => { if (props.expanded) void load() })
</script>

<template>
  <details :open="expanded || undefined" class="session-detail" @toggle="($event.currentTarget as HTMLDetailsElement).open && !failed && load()">
    <summary>{{ date }} · {{ entry.nombre }}</summary>
    <p v-if="pending" role="status">{{ t('ex.loading') }}</p>
    <p v-else-if="failed" role="alert">
      {{ t('flow.loadError') }} <button type="button" class="text-button" @click="load">{{ t('ex.retry') }}</button>
    </p>
    <article v-for="exercise in exercises" :key="exercise.id" class="flow-panel exercise-record">
      <h3>{{ exercise.nombre }}</h3>
      <MuscleGroups :groups="exercise.codigoMusculo?.split(',').map(codigo => ({ codigo })) ?? []" />
      <RecordedSets :exercise="exercise" />
    </article>
  </details>
</template>

<style scoped>
.session-detail { margin-top: .7rem; border: 1px solid var(--line); border-radius: .7rem; padding: .65rem .85rem; }
summary { cursor: pointer; font-weight: 650; }
.exercise-record { margin-block: .65rem 0; }
.exercise-record h3 { margin-top: 0; }
</style>
