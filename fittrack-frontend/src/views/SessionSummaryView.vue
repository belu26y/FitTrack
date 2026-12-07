<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { useI18n } from 'vue-i18n'
import AppLayout from '../layouts/AppLayout.vue'
import BackLink from '../components/common/BackLink.vue'
import ExerciseVisual from '../components/ExerciseVisual.vue'
import { getSessionSummary, type SegmentInput, type Session } from '../api/training'
const { t, te, locale } = useI18n(), route = useRoute()
const session = ref<Session>(), loading = ref(true), error = ref(false)
function metrics(set: SegmentInput) {
  const format = (value: number) => value.toLocaleString(locale.value, { maximumFractionDigits: 2 })
  return [
    set.carga == null ? '' : `${t('flow.weight')}: ${[format(set.carga), set.unidad].filter(Boolean).join(' ')}`,
    set.repeticiones == null ? '' : `${t('flow.reps')}: ${format(set.repeticiones)}`,
    set.duracion == null ? '' : t('flow.recordedDuration', { seconds: format(set.duracion) }),
  ].filter(Boolean).join(' · ')
}
let alive = true
async function load() {
  loading.value = true; error.value = false
  try { const value = await getSessionSummary(String(route.params.id)); if (alive) session.value = value }
  catch { if (alive) error.value = true }
  finally { if (alive) loading.value = false }
}
onMounted(() => { void load() }); onUnmounted(() => { alive = false })
</script>
<template>
  <AppLayout>
    <BackLink to="/app/progreso" /><p v-if="loading" role="status">
      {{ t('ex.loading') }}
    </p><p v-if="error" class="error" role="alert">
      {{ t('flow.loadError') }} <button class="text-button" @click="load">
        {{ t('ex.retry') }}
      </button>
    </p>
    <template v-if="session">
      <section class="flow-panel session-summary" :class="{ 'saved-workout': session.estado === 'COMPLETADO' }">
        <p class="eyebrow">
          {{ t(session.estado === 'PENDIENTE_COMPLETAR' ? 'final.dataPending' : session.estado === 'COMPLETADO' ? 'flow.workoutSaved' : `flow.states.${session.estado}`) }}
        </p><h1>{{ t(session.estado === 'PENDIENTE_COMPLETAR' ? 'final.pendingTitle' : 'final.summaryTitle') }}</h1><h2>{{ session.nombre }}</h2><p>{{ session.fecha }} · {{ t('flow.elapsed') }}: {{ Math.floor((session.duracion || 0) / 60) }}:{{ String((session.duracion || 0) % 60).padStart(2, '0') }}</p><p v-if="session.inicio">
          {{ t('final.startedAt') }}: {{ new Date(session.inicio).toLocaleString(locale) }}
        </p><p v-if="session.fin">
          {{ t('flow.finishedAt') }}: {{ new Date(session.fin).toLocaleString(locale) }}
        </p>
        <dl v-if="session.resumen" class="summary-metrics">
          <div v-for="metric in (['ejercicios', 'series', 'seriesFaltantes', 'seriesAdicionales', 'volumen'] as const)" :key="metric">
            <dt>{{ t(`final.summaryMetrics.${metric}`) }}</dt><dd>{{ Number(session.resumen[metric]).toLocaleString(locale, { maximumFractionDigits: 2 }) }}{{ metric === 'volumen' ? ' kg·rep' : '' }}</dd>
          </div>
        </dl><p v-if="session.resumen">
          {{ session.resumen.grupos.map(g => g.codigo && te(`ex.options.${g.codigo}`) ? t(`ex.options.${g.codigo}`) : g.nombre).join(', ') }}
        </p>
        <div class="profile-actions">
          <RouterLink v-if="session.estado === 'PENDIENTE_COMPLETAR'" class="primary exercise-action" :to="`/app/entrenamientos/${session.id}/completar`">{{ t('final.completeData') }}</RouterLink><RouterLink v-else-if="session.estado === 'EN_PROGRESO'" class="primary exercise-action" to="/app/entrenar">{{ t('flow.train') }}</RouterLink><RouterLink v-else class="primary exercise-action" to="/app/progreso">{{ t('final.viewProgress') }}</RouterLink><RouterLink class="secondary exercise-action" to="/app">{{ t('final.goHome') }}</RouterLink>
        </div>
      </section><section v-for="e in session.ejercicios" :key="e.id" class="flow-panel summary-exercise">
        <ExerciseVisual class="summary-visual" :exercise="e" /><h2>{{ e.nombre }}</h2><p v-if="e.sustitucion">
          {{ t('flow.substituted', { name: e.nombrePlanificado }) }}
        </p><p>{{ t('flow.completedSets', { done: e.registros.length, total: e.series }) }}</p><p v-if="!e.registros.length">
          {{ t('final.noRecordedSets') }}
        </p><ol v-else class="summary-sets">
          <li v-for="s in e.registros" :key="s.numero">
            <span v-if="s.rir != null" class="rir-summary">{{ t('rir.recorded', { value: s.rir }) }}</span>
            <strong>{{ t('flow.setNumber', { number: s.numero }) }} <span v-if="s.numero > (e.seriesProgramadas ?? e.series)">{{ t('final.extraSet') }}</span></strong>
            <p v-if="metrics(s)">{{ metrics(s) }}</p>
            <ol v-if="s.segmentos?.length">
              <li v-for="(drop, i) in s.segmentos" :key="i">
                {{ t('round.dropNumber', { number: i + 1 }) }}<span v-if="metrics(drop)"> · {{ metrics(drop) }}</span>
              </li>
            </ol>
          </li>
        </ol>
      </section>
    </template>
  </AppLayout>
</template>

<style scoped>
.saved-workout { border-top: 3px solid #18834d; }
</style>
