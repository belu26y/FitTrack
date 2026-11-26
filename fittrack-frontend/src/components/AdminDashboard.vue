<script setup lang="ts">
import { computed, defineAsyncComponent, onUnmounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '../stores/auth'

const MetricChart = defineAsyncComponent(() => import('./MetricChart.vue'))
interface Summary {
  usuarios: number; activos30: number; entrenamientos: number; propuestas: number
  rutinasManuales: number; rutinasIa: number; desde: string; hasta: string
  serie: { fecha: string; registros: number; entrenamientos: number }[]
}
const { t, locale } = useI18n()
const auth = useAuthStore()
const period = ref('6m')
const summary = ref<Summary>()
const loading = ref(false), error = ref(false)
let request = 0
const zone = Intl.DateTimeFormat().resolvedOptions().timeZone || 'America/La_Paz'
async function load() {
  const sequence = ++request
  loading.value = true; error.value = false; summary.value = undefined
  try {
    const params = new URLSearchParams({ periodo: period.value, zona: zone })
    const result = await auth.authorized<Summary>('/api/v1/admin/dashboard?' + params)
    if (sequence === request) summary.value = result
  } catch { if (sequence === request) error.value = true }
  finally { if (sequence === request) loading.value = false }
}
watch(period, load, { immediate: true })
onUnmounted(() => { request++ })
const formatDate = (date: string, options: Intl.DateTimeFormatOptions) =>
  new Intl.DateTimeFormat(locale.value, { ...options, timeZone: 'UTC' }).format(new Date(date + 'T00:00:00Z'))
const labels = computed(() => summary.value?.serie.map(row => formatDate(row.fecha,
  period.value === '30d' ? { day: 'numeric', month: 'short' } : { month: 'short', year: '2-digit' })) ?? [])
const cards = [
  { key: 'usuarios', title: 'users', detail: 'historical', icon: 'M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2m11-14a4 4 0 1 1-8 0 4 4 0 0 1 8 0m9 14v-2a4 4 0 0 0-3-4m-3-12a4 4 0 0 1 0 8' },
  { key: 'activos30', title: 'active', detail: 'activeSource', icon: 'M2 12h5l3-7 4 14 3-7h5' },
  { key: 'entrenamientos', title: 'completed', detail: 'selectedPeriod', icon: 'm5 12 4 4L19 6' },
  { key: 'propuestas', title: 'proposals', detail: 'proposalSource', icon: 'M12 2v6m0 8v6M2 12h6m8 0h6m-5-5-2 2m-6 6-2 2m0-10 2 2m6 6 2 2' },
] as const
</script>

<template>
  <section class="admin-dashboard" aria-labelledby="admin-overview">
    <header class="overview-header">
      <h2 id="admin-overview">
        {{ t('admin.dashboard') }}
      </h2>
      <div class="overview-period">
        <label for="admin-period">{{ t('adminOverview.period') }}</label>
        <select id="admin-period" v-model="period">
          <option v-for="option in ['30d', '6m', '12m']" :key="option" :value="option">
            {{ t('adminOverview.' + option) }}
          </option>
        </select>
      </div>
    </header>
    <p v-if="loading" role="status">
      {{ t('ex.loading') }}
    </p>
    <div v-else-if="error" class="flow-panel">
      <p class="error" role="alert">
        {{ t('adminOverview.error') }}
      </p>
      <button type="button" class="secondary" @click="load">
        {{ t('ex.retry') }}
      </button>
    </div>
    <template v-else-if="summary">
      <p class="overview-range">
        {{ t('adminOverview.range', { from: formatDate(summary.desde, { dateStyle: 'medium' }), to: formatDate(summary.hasta, { dateStyle: 'medium' }) }) }}
      </p>
      <div class="overview-cards">
        <article v-for="card in cards" :key="card.key" class="flow-panel overview-card">
          <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path :d="card.icon" /></svg>
          <h3>{{ t('adminOverview.' + card.title) }}</h3>
          <strong>{{ new Intl.NumberFormat(locale).format(summary[card.key]) }}</strong>
          <p>{{ t('adminOverview.' + card.detail) }}</p>
        </article>
      </div>
      <div class="analytics-grid overview-charts">
        <article class="flow-panel">
          <h3>{{ t('adminOverview.growth') }}</h3>
          <MetricChart v-if="summary.serie.some(row => row.registros)" type="line" :labels="labels" :values="summary.serie.map(row => row.registros)" :title="t('adminOverview.growth')" :unit="t('adminOverview.accountsUnit')" />
          <p v-else>
            {{ t('adminOverview.noActivity') }}
          </p>
        </article>
        <article class="flow-panel">
          <h3>{{ t('adminOverview.completed') }}</h3>
          <MetricChart v-if="summary.entrenamientos" type="bar" :labels="labels" :values="summary.serie.map(row => row.entrenamientos)" :title="t('adminOverview.completed')" :unit="t('adminOverview.sessionsUnit')" />
          <p v-else>
            {{ t('adminOverview.noActivity') }}
          </p>
        </article>
        <article class="flow-panel">
          <h3>{{ t('adminOverview.routines') }}</h3>
          <MetricChart v-if="summary.rutinasManuales || summary.rutinasIa" type="bar" :labels="[t('adminOverview.manual'), t('adminOverview.ai')]" :values="[summary.rutinasManuales, summary.rutinasIa]" :title="t('adminOverview.routines')" :unit="t('adminOverview.routinesUnit')" />
          <p v-else>
            {{ t('adminOverview.noActivity') }}
          </p>
        </article>
      </div>
    </template>
  </section>
</template>

<style scoped>
.overview-header,.overview-period { display:flex; flex-wrap:wrap; align-items:center; gap:.75rem; }
.overview-header { justify-content:space-between; }
.overview-period select { width:auto; max-width:100%; }
.overview-range,.overview-card p { color:var(--muted); }
.overview-cards { display:grid; grid-template-columns:repeat(auto-fit,minmax(min(100%, 13rem),1fr)); gap:1rem; margin-bottom:1.5rem; }
.overview-card { margin:0; }
.overview-card svg,.overview-card strong { color:var(--accent); }
.overview-card strong { display:block; font-size:clamp(1.75rem,4vw,2.5rem); }
.overview-card p { margin:.3rem 0 0; font-size:.875rem; }
.overview-charts > article { margin:0; }
.overview-charts { margin-bottom:1.5rem; }
</style>
