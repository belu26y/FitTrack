<script setup lang="ts">
import { useI18n } from 'vue-i18n'
import PreferencesControls from '../components/common/PreferencesControls.vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '../stores/auth'
const { t } = useI18n()
const auth = useAuthStore()
const router = useRouter()
async function logout() { await auth.logout(); await router.replace('/login') }
</script>
<template>
  <main id="main" class="dashboard">
    <nav class="app-nav" :aria-label="t('dashboard.navigation')">
      <RouterLink to="/app" aria-current="page">{{ t('dashboard.overview') }}</RouterLink><div class="shell-tools">
        <span>{{ t('dashboard.workspace') }}</span><PreferencesControls />
      </div>
    </nav>
    <section class="dashboard-heading">
      <div>
        <p class="eyebrow">
          {{ t('dashboard.eyebrow') }}
        </p><h1>{{ t('dashboard.greeting') }}</h1><p>{{ t('dashboard.intro') }}</p>
      </div><button class="secondary" :disabled="auth.loading" @click="logout">
        {{ t(auth.loading ? 'dashboard.signingOut' : 'dashboard.logout') }}
      </button>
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
  </main>
</template>
