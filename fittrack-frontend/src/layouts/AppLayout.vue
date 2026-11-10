<script setup lang="ts">
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import PreferencesControls from '../components/common/PreferencesControls.vue'
import { useAuthStore } from '../stores/auth'
import gymBackground from '../assets/gym-background.jpg'
import AppToast from '../components/common/AppToast.vue'
const { t } = useI18n()
const auth = useAuthStore()
const router = useRouter()
async function logout() { await auth.logout(); await router.replace('/login') }
</script>
<template>
  <div class="authenticated-layout" :style="{ '--app-gym-image': `url(${gymBackground})` }">
    <main id="main" class="dashboard">
      <nav class="app-nav" :aria-label="t('dashboard.navigation')">
        <div class="app-links">
          <RouterLink to="/app" exact-active-class="active">{{ t('dashboard.overview') }}</RouterLink>
          <RouterLink to="/app/perfil" active-class="active">{{ t('profile.nav') }}</RouterLink>
        </div>
        <div class="shell-tools">
          <PreferencesControls />
          <button class="secondary" :disabled="auth.loading" @click="logout">
            {{ t(auth.loading ? 'dashboard.signingOut' : 'dashboard.logout') }}
          </button>
        </div>
      </nav>
      <slot />
      <AppToast />
    </main>
  </div>
</template>
