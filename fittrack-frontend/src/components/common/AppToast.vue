<script setup lang="ts">
import { useI18n } from 'vue-i18n'
import { useToastStore } from '../../stores/toast'
const toast = useToastStore()
const { t } = useI18n()
</script>
<template>
  <div class="toast-region" role="status" aria-live="polite" aria-atomic="true">
    <Transition name="save-toast">
      <p v-if="toast.message" class="app-toast" :class="{ 'app-toast--save': ['flow.saved', 'flow.routineSaved'].includes(toast.message) }">
        {{ t(toast.message) }}
      </p>
    </Transition>
  </div>
</template>

<style scoped>
@media (prefers-reduced-motion: no-preference) {
  .app-toast--plan.plan-toast-leave-active { transition: opacity .18s ease; }
  .app-toast--plan.plan-toast-leave-to { opacity: 0; }
}
@media (max-width: 900px) {
  .app-toast--plan { margin-bottom: calc(60px + env(safe-area-inset-bottom)); }
}
</style>
