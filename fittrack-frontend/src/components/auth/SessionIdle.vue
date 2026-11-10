<script setup lang="ts">
import { onUnmounted, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '../../stores/auth'
import { useIdleStore } from '../../stores/idle'
const auth = useAuthStore()
const idle = useIdleStore()
const route = useRoute()
const router = useRouter()
const { t } = useI18n()
watch(() => auth.authenticated && route.meta.requiresAuth ? auth.user?.idUsuario : null, user => {
  if (user) idle.start(user, () => {
    void auth.logout()
    void router.replace('/login')
  })
  else idle.stop(!auth.authenticated)
}, { immediate: true, flush: 'sync' })
onUnmounted(() => idle.stop())
</script>
<template>
  <aside v-if="idle.warning" class="idle-warning" role="alert" aria-labelledby="idle-warning-title">
    <p id="idle-warning-title">
      {{ t('idle.warning') }}
    </p>
    <button class="primary" type="button" @click="idle.recordActivity">
      {{ t('idle.continue') }}
    </button>
  </aside>
</template>
