<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import BackLink from '../components/common/BackLink.vue'
import AppLayout from '../layouts/AppLayout.vue'
import { ApiError } from '../api/client'
import { getIaContext, type IaContext } from '../api/training'
const { t, te } = useI18n()
const data = ref<IaContext>(), loading = ref(true), blocked = ref(false), error = ref(false)
let alive = true
async function load() {
  loading.value = true; error.value = false; blocked.value = false
  try { const value = await getIaContext(); if (alive) data.value = value }
  catch (e) { if (alive) { blocked.value = e instanceof ApiError && e.status === 409; error.value = !blocked.value } }
  finally { if (alive) loading.value = false }
}
onMounted(() => { void load() }); onUnmounted(() => { alive = false })
</script>
<template>
  <AppLayout>
    <BackLink to="/app/rutinas" /><h1>{{ t('round.generateIa') }}</h1>
    <p v-if="loading" role="status">
      {{ t('round.checkingGoals') }}
    </p>
    <section v-else-if="blocked" class="flow-panel">
      <p role="alert">
        {{ t('round.goalsRequired') }}
      </p><RouterLink class="primary exercise-action" to="/app/perfil">{{ t('round.goProfile') }}</RouterLink>
    </section>
    <p v-else-if="error" role="alert">
      {{ t('flow.loadError') }} <button class="text-button" @click="load">
        {{ t('ex.retry') }}
      </button>
    </p>
    <section v-else-if="data" class="flow-panel">
      <h2>{{ t('round.iaContext') }}</h2><h3>{{ t('profile.fields.idsObjetivos') }}</h3><ul>
        <li v-for="goal in data.objetivos" :key="goal.idObjetivo">
          {{ te(`profile.goals.${goal.nombre}`) ? t(`profile.goals.${goal.nombre}`) : goal.nombre }}
        </li>
      </ul><dl><dt>{{ t('ex.difficulty') }}</dt><dd>{{ data.experiencia ? t(`ex.levels.${data.experiencia}`) : t('ex.none') }}</dd><dt>{{ t('round.availability') }}</dt><dd>{{ data.disponibilidad ?? '—' }}</dd></dl><p>{{ t('round.iaOrientative') }}</p><p class="profile-note">
        {{ t('round.iaNotConnected') }}
      </p>
    </section>
  </AppLayout>
</template>
