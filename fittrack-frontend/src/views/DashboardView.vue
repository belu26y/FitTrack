<script setup lang="ts">
import { useI18n } from 'vue-i18n'
import { onMounted } from 'vue'
import AppLayout from '../layouts/AppLayout.vue'
import { useProfileStore } from '../stores/profile'
import { useAuthStore } from '../stores/auth'
const { t } = useI18n()
const auth = useAuthStore()
const profile = useProfileStore()
onMounted(() => { void profile.load() })
</script>
<template>
  <AppLayout>
    <section class="dashboard-heading">
      <div>
        <p class="eyebrow">
          {{ t('dashboard.eyebrow') }}
        </p><h1>{{ t('dashboard.greeting') }}</h1><p>{{ t('dashboard.intro') }}</p>
      </div>
    </section>
    <p v-if="profile.loading" role="status">
      {{ t('profile.loading') }}
    </p>
    <p v-else-if="profile.error" class="error" role="alert">
      {{ t('profile.loadError') }} <button class="text-button" @click="profile.load">
        {{ t('profile.retry') }}
      </button>
    </p>
    <section v-else-if="profile.profile && !profile.profile.perfilCompleto && !profile.deferred" class="profile-invitation" aria-labelledby="onboarding-title">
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
    <section class="session-card">
      <div><span class="status-dot" aria-hidden="true"></span><strong>{{ t('dashboard.active') }}</strong><p>{{ t('dashboard.sessionDescription') }}</p></div><dl><div><dt>{{ t('login.email') }}</dt><dd>{{ auth.user?.correo }}</dd></div><div><dt>{{ t('dashboard.role') }}</dt><dd>{{ auth.user?.rol }}</dd></div></dl>
    </section>
    <h2 class="modules-title">
      {{ t('dashboard.next') }}
    </h2><div class="module-grid">
      <article v-for="(module, index) in ['routines', 'workouts', 'progress']" :key="module" class="module-card">
        <span class="module-number" aria-hidden="true">0{{ index + 1 }}</span><span class="badge">{{ t('common.soon') }}</span><h3>{{ t(`modules.${module}`) }}</h3><p>{{ t(`modules.${module}Description`) }}</p><div class="module-line" aria-hidden="true"></div>
      </article>
    </div>
  </AppLayout>
</template>
