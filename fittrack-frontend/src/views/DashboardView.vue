<script setup lang="ts">
import AppFooter from '../components/common/AppFooter.vue'
import ProfilePhoto from '../components/ProfilePhoto.vue'
import { useI18n } from 'vue-i18n'
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { exerciseName, trainingRegion, getToday, type Today } from '../api/training'
import upperImage from '../assets/training/upper.svg'
import lowerImage from '../assets/training/lower.svg'
import fullImage from '../assets/training/full.svg'
import AppLayout from '../layouts/AppLayout.vue'
import { useProfileStore } from '../stores/profile'
import { useAuthStore } from '../stores/auth'
const { t } = useI18n()
const auth = useAuthStore()
const today = ref<Today>(), todayError = ref(false)
let alive = true
const name = computed(() => profile.profile?.nombre || profile.profile?.nombreUsuario || auth.user?.correo.split('@')[0] || '')
const region = computed(() => trainingRegion(today.value?.rutina?.codigosGrupos))
const regionImage = computed(() => ({ upper: upperImage, lower: lowerImage, full: fullImage })[region.value])
async function loadToday() { todayError.value = false; try { const d = await getToday(); if (alive) today.value = d } catch { if (alive) todayError.value = true } }
onUnmounted(() => { alive = false })
const profile = useProfileStore()
onMounted(() => { void profile.load(); void loadToday() })
</script>
<template>
  <AppLayout>
    <section class="dashboard-heading greeting">
      <div>
        <p class="eyebrow">
          {{ t('dashboard.eyebrow') }}
        </p><h1>{{ t('flow.hello', { name }) }}</h1><p>{{ t('dashboard.intro') }}</p>
        <RouterLink class="primary exercise-action" to="/app/progreso">{{ t('final.viewProgress') }}</RouterLink>
      </div>
      <ProfilePhoto class="greeting-photo" :initials="name.slice(0, 1).toUpperCase()" />
    </section>
    <p v-if="profile.loading" role="status">
      {{ t('profile.loading') }}
    </p>
    <p v-else-if="profile.error" class="error" role="alert">
      {{ t('profile.loadError') }} <button class="text-button" @click="profile.load">
        {{ t('profile.retry') }}
      </button>
    </p>
    <section v-else-if="profile.profile && !profile.completeForWeb && !profile.deferred" class="profile-invitation" aria-labelledby="onboarding-title">
      <h2 id="onboarding-title">
        {{ t('profile.inviteTitle') }}
      </h2>
      <p>{{ t('profile.inviteDescription') }}</p>
      <div class="profile-actions">
        <RouterLink class="primary" to="/app/perfil">{{ t('profile.complete') }}</RouterLink>
        <button class="text-button" @click="profile.deferred = true">
          {{ t('profile.later') }}
        </button>
      </div>
    </section>
    <section class="flow-panel today-panel">
      <div class="today-content">
        <RouterLink v-if="profile.profile && !profile.completeForWeb && profile.deferred" class="text-button" to="/app/perfil">
          {{ t('profile.complete') }}
        </RouterLink>
        <p v-if="today?.racha !== undefined" class="workout-streak" :class="{ inactive: today.racha === 0 }">
          <span aria-hidden="true">🔥</span> {{ t('flow.streak', today.racha) }}
        </p>
        <h2>{{ t('flow.today') }}</h2>
        <p v-if="todayError" class="error" role="alert">
          {{ t('flow.loadError') }} <button class="text-button" @click="loadToday">
            {{ t('ex.retry') }}
          </button>
        </p>
        <p v-else-if="!today" role="status">
          {{ t('ex.loading') }}
        </p>
        <template v-else>
          <h3 v-if="today.estado !== 'RUTINA'">
            {{ t(`flow.todayStates.${today.estado}`) }}
          </h3>
          <h2 v-if="today.completado">{{ today.completado.nombre }}</h2>
          <template v-else-if="today.rutina">
            <h2>{{ today.rutina.nombre }}</h2><p>{{ today.rutina.musculos }}</p><p>{{ t('flow.exerciseCount', { count: today.rutina.ejercicios.length }) }} · {{ t('flow.estimatedMinutes', { count: today.minutosEstimados }) }}</p><ul>
              <li v-for="(e, i) in today.rutina.ejercicios" :key="i">
                {{ exerciseName(e) }}
              </li>
            </ul><RouterLink class="primary exercise-action" to="/app/entrenar">{{ t('analysisHub.dailyStatus') }}</RouterLink>
          </template>
          <RouterLink v-else class="primary exercise-action" to="/app/rutinas">{{ t('flow.planTraining') }}</RouterLink>
        </template>
      </div><figure class="today-art">
        <img :src="regionImage" :alt="t(`round.regions.${region}`)">
      </figure>
    </section>
    <AppFooter>
      <div><RouterLink to="/app/ejercicios">{{ t('ex.title') }}</RouterLink> · <RouterLink to="/app/perfil">{{ t('flow.profile') }}</RouterLink></div>
    </AppFooter>
  </AppLayout>
</template>

<style scoped>
.greeting { display: flex; align-items: center; justify-content: space-between; gap: 1rem; }
.greeting-photo { flex: none; }
.greeting-photo :deep(.avatar-fallback) { width: clamp(56px, 10vw, 72px); height: clamp(56px, 10vw, 72px); border-radius: 50%; }
.workout-streak { display: inline-flex; gap: .35rem; align-items: center; font-weight: 700; }
.workout-streak.inactive span { filter: grayscale(1); opacity: .65; }
</style>
