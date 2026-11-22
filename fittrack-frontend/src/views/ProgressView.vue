<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import MetricChart from '../components/MetricChart.vue'
import AppLayout from '../layouts/AppLayout.vue'
import { getProgress, getTrends, loadHistory, summaryPath, type Progress, type Trend } from '../api/training'
import { useNotificationsStore } from '../stores/notifications'
const { t, te, locale } = useI18n()
const data = ref<Progress>(), loading = ref(true), error = ref(false)
const trends = ref<Trend[]>([]), trendBusy = ref(false), trendError = ref(false)
const notifications = useNotificationsStore()
async function loadTrends(refresh = false) {
  trendBusy.value = true; trendError.value = false
  try {
    const result = await getTrends(refresh)
    if (alive) trends.value = result
    if (refresh) void notifications.refresh()
  } catch { if (alive) trendError.value = true }
  finally { if (alive) trendBusy.value = false }
}
let alive = true
const evolution = computed(() => [...(data.value?.evolucion ?? [])].reverse())
const selectedExercise = ref(''), loads = ref<{ fecha: string; carga: number }[]>([]), loadError = ref(false), loadingCurve = ref(false)
let curveSequence = 0
watch(selectedExercise, async id => {
  const current = ++curveSequence; loads.value = []; loadError.value = false
  if (!id) { loadingCurve.value = false; return }
  loadingCurve.value = true
  try { const values = await loadHistory(Number(id)); if (alive && current === curveSequence) loads.value = [...values].reverse() }
  catch { if (alive && current === curveSequence) loadError.value = true }
  finally { if (alive && current === curveSequence) loadingCurve.value = false }
})
async function load() { loading.value = true; error.value = false; try { const p = await getProgress(); if (alive) data.value = p } catch { if (alive) error.value = true } finally { if (alive) loading.value = false } }
onMounted(() => { void load(); void loadTrends() }); onUnmounted(() => { alive = false; curveSequence++ })
</script>
<template>
  <AppLayout>
    <h1>{{ t('flow.progress') }}</h1><p>{{ t('flow.progressIntro') }}</p><p v-if="loading" role="status">
      {{ t('ex.loading') }}
    </p><p v-if="error" class="error" role="alert">
      {{ t('flow.loadError') }} <button class="text-button" @click="load">
        {{ t('ex.retry') }}
      </button>
    </p>
    <section class="flow-panel">
      <h2>{{ t('trends.title') }}</h2>
      <button class="secondary" :disabled="trendBusy" @click="loadTrends(true)">
        {{ t('trends.refresh') }}
      </button>
      <p v-if="trendBusy" role="status">
        {{ t('ex.loading') }}
      </p>
      <p v-else-if="trendError" role="alert">
        {{ t('flow.loadError') }}
      </p>
      <p v-else-if="!trends.length">
        {{ t('trends.empty') }}
      </p>
      <div v-if="trends.length" class="analytics-grid">
        <article v-for="trend in trends" :key="trend.id" class="flow-panel">
          <h3>{{ trend.nombre ?? t(`trends.metrics.${trend.metrica}`) }}</h3>
          <small v-if="trend.nombre">{{ t(`trends.metrics.${trend.metrica}`) }}</small>
          <strong>{{ t(`trends.states.${trend.estado}`) }}</strong>
          <p>{{ t(`trends.messages.${trend.estado}`) }}</p>
          <p>{{ trend.inicio }} – {{ trend.fin }}</p>
          <small>{{ t('trends.updated') }}: {{ new Date(trend.actualizacion).toLocaleString(locale) }}</small>
        </article>
      </div>
    </section>
    <template v-if="data">
      <section v-if="data.comparaciones?.length" class="flow-panel">
        <h2>{{ t('periodProgress.title') }}</h2>
        <p>{{ t('periodProgress.help') }}</p>
        <details v-for="comparison in data.comparaciones" :key="comparison.tipo">
          <summary>{{ t('periodProgress.' + comparison.tipo) }}</summary>
          <ul>
            <li v-for="(period, index) in [comparison.anterior, comparison.reciente]" :key="period.inicio">
              <strong>{{ t(index === 0 ? 'periodProgress.previous' : 'periodProgress.recent') }}</strong>
              · {{ period.inicio }} – {{ period.fin }}
              · {{ t('periodProgress.counts', { sesiones: period.sesiones, dias: period.dias, ejercicios: period.ejercicios }) }}
              <span v-if="period.volumen !== null"> · {{ Number(period.volumen).toLocaleString(locale) }} kg·rep</span>
            </li>
          </ul>
          <p>{{ t('periodProgress.sessionChange', { change: (comparison.reciente.sesiones - comparison.anterior.sesiones).toLocaleString(locale, { signDisplay: 'exceptZero' }) }) }}</p>
          <p v-if="!comparison.ejercicios.length">
            {{ t('trends.states.DATOS_INSUFICIENTES') }}
          </p>
          <ul v-else>
            <li v-for="exercise in comparison.ejercicios" :key="exercise.id + ':' + exercise.metrica">
              <strong>{{ locale === 'en' ? exercise.nombreEn || exercise.nombre : exercise.nombre }}</strong>
              · {{ exercise.estado === 'DESCENSO' ? t('periodProgress.decrease') : t('trends.states.' + exercise.estado) }}
              <span v-if="exercise.metrica">
                · {{ t('periodProgress.' + (exercise.metrica === 'REPETICIONES' && exercise.referencia === 0 ? 'bodyweight' : exercise.metrica), exercise) }}
                · {{ t('periodProgress.samples', exercise) }}
              </span>
            </li>
          </ul>
        </details>
      </section>
      <section v-if="data.historial[0]" class="flow-panel last-workout">
        <p class="eyebrow">
          {{ t('final.lastWorkout') }}
        </p><h2><RouterLink :to="summaryPath(data.historial[0])">{{ data.historial[0].nombre }}</RouterLink></h2><p>{{ data.historial[0].fecha }} · {{ t(`flow.states.${data.historial[0].estado}`) }}</p><p>{{ Math.round((data.historial[0].duracion || 0) / 60) }} min · {{ Number(data.historial[0].volumen).toLocaleString(locale) }} kg·rep · {{ t('flow.exerciseCount', { count: data.historial[0].ejercicios }) }}</p>
      </section>
      <div class="metrics-grid">
        <article v-for="metric in (['completados', 'volumen', 'segundos', 'semana', 'mes'] as const)" :key="metric" class="flow-panel">
          <h2>{{ t(`flow.metrics.${metric}`) }}</h2><strong>{{ metric === 'segundos' ? Math.round(data[metric] / 60) : Number(data[metric]).toLocaleString(undefined, { maximumFractionDigits: 2 }) }}</strong><small v-if="metric === 'volumen'">kg·rep</small><small v-if="metric === 'segundos'">min</small>
        </article>
      </div><p class="profile-note">
        {{ t('flow.volumeHelp') }}
      </p>
      <section class="flow-panel">
        <h2>{{ t('flow.evolution') }}</h2><p v-if="evolution.length < 2">
          {{ t('flow.notEnough') }}
        </p><MetricChart v-else type="line" :title="t('flow.evolution')" unit="kg·rep" :labels="evolution.map(p => p.fecha)" :values="evolution.map(p => Number(p.volumen))" />
      </section>
      <div class="analytics-grid">
        <section class="flow-panel">
          <h2>{{ t('round.frequency') }}</h2><p v-if="!data.frecuencia?.length">
            {{ t('flow.noHistory') }}
          </p><MetricChart v-else type="bar" :title="t('round.frequency')" :unit="t('round.sessions')" :labels="[...data.frecuencia].reverse().map(p => p.fecha)" :values="[...data.frecuencia].reverse().map(p => Number(p.sesiones))" />
        </section>
        <section class="flow-panel">
          <h2>{{ t('round.distribution') }}</h2><p>{{ t('round.distributionHelp') }}</p><p v-if="!data.distribucion?.length">
            {{ t('flow.noHistory') }}
          </p><MetricChart v-else type="doughnut" :title="t('round.distribution')" :unit="t('flow.exercises')" :labels="data.distribucion.map(p => te(`ex.options.${p.codigo}`) ? t(`ex.options.${p.codigo}`) : p.nombre)" :values="data.distribucion.map(p => Number(p.realizados))" />
        </section>
      </div>
      <section class="flow-panel">
        <h2>{{ t('round.loadEvolution') }}</h2><label for="load-exercise">{{ t('flow.exercises') }}</label><select id="load-exercise" v-model="selectedExercise">
          <option value="">
            {{ t('round.chooseHistoryExercise') }}
          </option><option v-for="e in data.ejercicios" :key="e.id" :value="String(e.id)">
            {{ locale === 'en' ? e.nombreEn || e.nombre : e.nombre }}
          </option>
        </select><p v-if="loadingCurve" role="status">
          {{ t('ex.loading') }}
        </p><p v-else-if="loadError" role="alert">
          {{ t('flow.loadError') }}
        </p><p v-else-if="loads.length < 2">
          {{ t('flow.notEnough') }}
        </p><MetricChart v-else type="line" :title="t('round.loadEvolution')" unit="kg" :labels="loads.map(p => p.fecha)" :values="loads.map(p => Number(p.carga))" />
      </section>
      <section class="flow-panel">
        <h2>{{ t('flow.history') }}</h2><p v-if="!data.historial.length">
          {{ t('flow.noHistory') }}
        </p><ol v-else class="history-list">
          <li v-for="s in data.historial" :key="s.id">
            <div><RouterLink :to="summaryPath(s)">{{ s.nombre }}</RouterLink><p>{{ s.fecha }} · {{ t(`flow.states.${s.estado}`) }}</p></div><p>{{ Math.round((s.duracion || 0) / 60) }} min · {{ s.ejercicios }} {{ t('flow.exercises') }} · {{ Number(s.volumen).toLocaleString() }} kg·rep</p>
          </li>
        </ol>
      </section>
    </template>
  </AppLayout>
</template>
