<script setup lang="ts">
import { useI18n } from 'vue-i18n'
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { navigationSection } from '../router/navigation'
import BrandLogo from '../components/common/BrandLogo.vue'
import { useNotificationsStore } from '../stores/notifications'
import PreferencesControls from '../components/common/PreferencesControls.vue'
import { useAuthStore } from '../stores/auth'
import gymBackground from '../assets/gym-background.jpg'
import AppToast from '../components/common/AppToast.vue'
const { t } = useI18n()
const auth = useAuthStore()
const notifications = useNotificationsStore()
const router = useRouter()
const route = useRoute()
const admin = computed(() => auth.user?.rol === 'ADMINISTRADOR')
const active = computed(() => navigationSection(route.path))
const destinations = [
  { to: '/app', label: 'flow.home', icon: 'm3 10 9-7 9 7v10H3zM9 20v-8h6v8' },
  { to: '/app/rutinas', label: 'flow.routines', icon: 'M8 5H4v16h16V5h-4M8 3h8v4H8zM8 12h8M8 16h6' },
  { to: '/app/ejercicios', label: 'ex.title', class: 'desktop-exercises', icon: 'M2 12h20M5 7v10M8 5v14M16 5v14M19 7v10' },
  { to: '/app/entrenar', label: 'flow.train', icon: 'm9 4 10 8-10 8z' },
  { to: '/app/progreso', label: 'flow.progress', icon: 'M4 3v17h17M8 15l4-5 4 2 5-7' },
  { to: '/app/notificaciones', label: 'final.notifications', class: 'desktop-notifications', icon: 'M5 17h14l-2-4V9a5 5 0 0 0-10 0v4zM10 21h4' },
  { to: '/app/perfil', label: 'flow.profile', icon: 'M20 21v-3a8 8 0 0 0-16 0v3M16 7a4 4 0 1 1-8 0 4 4 0 0 1 8 0' },
]
async function logout() { await auth.logout(); await router.replace('/login') }
</script>
<template>
  <div class="authenticated-layout" :style="{ '--app-gym-image': `url(${gymBackground})` }">
    <nav class="app-nav app-sidebar" :aria-label="t('dashboard.navigation')">
      <RouterLink class="sidebar-brand" :to="admin ? '/admin' : '/app'"><BrandLogo /></RouterLink>
      <div v-if="!admin" class="app-links">
        <RouterLink v-for="destination in destinations" :key="destination.to" :to="destination.to" active-class="" exact-active-class="" :class="[destination.class, { active: active === destination.to }]" :aria-current="active === destination.to ? 'page' : undefined">
          <svg class="nav-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path :d="destination.icon" /></svg><span class="nav-label">{{ t(destination.label) }}</span><span v-if="destination.to === '/app/notificaciones' && notifications.count" class="notification-badge">{{ notifications.count }}</span>
        </RouterLink>
      </div>
      <div class="shell-tools">
        <div v-if="!admin" class="mobile-shortcuts">
          <RouterLink to="/app/ejercicios" :aria-current="active === '/app/ejercicios' ? 'page' : undefined">{{ t('ex.title') }}</RouterLink><RouterLink to="/app/notificaciones" :aria-current="active === '/app/notificaciones' ? 'page' : undefined">{{ t('final.notifications') }}<span v-if="notifications.count" class="notification-badge">{{ notifications.count }}</span></RouterLink>
        </div>
        <PreferencesControls show-label :settings-link="!admin" />
        <RouterLink v-if="admin" class="secondary admin-entry" to="/admin">{{ t('admin.title') }}</RouterLink>
        <button class="secondary" :aria-busy="auth.loading" :disabled="auth.loading" @click="logout">
          {{ t(auth.loading ? 'dashboard.signingOut' : 'dashboard.logout') }}
        </button>
      </div>
    </nav>
    <main id="main" class="dashboard">
      <slot />
      <AppToast />
    </main>
  </div>
</template>
