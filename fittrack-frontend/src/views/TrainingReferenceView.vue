<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import AppLayout from '../layouts/AppLayout.vue'
import { currentSession, getToday, summaryPath, type Session, type Today } from '../api/training'

const { t } = useI18n()
const today = ref<Today>(), session = ref<Session>(), failed = ref(false)
onMounted(async () => {
  const [day, active] = await Promise.allSettled([getToday(), currentSession()])
  if (day.status === 'fulfilled') today.value = day.value
  else failed.value = true
  if (active.status === 'fulfilled' && active.value.id) session.value = active.value
})
</script>

<template>
  <AppLayout>
    <h1>{{ t('analysisHub.dailyStatus') }}</h1>
    <section class="flow-panel">
      <p>{{ t('analysisHub.mobileOnly') }}</p>
      <p v-if="failed" role="alert">{{ t('flow.loadError') }}</p>
      <p v-else-if="!today" role="status">{{ t('ex.loading') }}</p>
      <template v-else>
        <h2>{{ today.completado?.nombre || today.rutina?.nombre }}</h2>
        <p>{{ t('flow.todayStates.' + today.estado) }}</p>
        <p v-if="today.completado">{{ today.completado.resumen.grupos.map(group => group.nombre).join(' · ') }}</p>
        <p v-else-if="today.rutina?.musculos">{{ today.rutina.musculos }}</p>
      </template>
      <p v-if="session">
        <RouterLink :to="summaryPath(session)">{{ session.nombre }} · {{ t('flow.states.' + session.estado) }}</RouterLink>
      </p>
      <RouterLink to="/app/progreso">{{ t('final.viewProgress') }}</RouterLink>
    </section>
  </AppLayout>
</template>
