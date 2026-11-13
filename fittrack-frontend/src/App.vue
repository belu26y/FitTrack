<script setup lang="ts">
import BrandLogo from './components/common/BrandLogo.vue'
import SessionIdle from './components/auth/SessionIdle.vue'
import { useAuthStore } from './stores/auth'
import { usePreferencesStore } from './stores/preferences'
import { useI18n } from 'vue-i18n'
usePreferencesStore()
const auth = useAuthStore()
const { t } = useI18n()
</script>
<template>
  <a class="skip-link" href="#main">{{ t('common.skip') }}</a>
  <header v-if="$route.matched.length && $route.name !== 'login'" class="topbar" :class="{ 'authenticated-topbar': auth.authenticated }">
    <RouterLink class="brand" to="/"><BrandLogo /></RouterLink>
  </header>
  <main v-if="!auth.initialized" id="main" class="loading" role="status">
    {{ t('common.loading') }}
  </main>
  <RouterView v-else :key="$route.path" />
  <SessionIdle />
</template>
