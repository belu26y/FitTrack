<script setup lang="ts">
import { useI18n } from 'vue-i18n'
import { useToastStore } from '../../stores/toast'
const toast = useToastStore()
const { t } = useI18n()
</script>
<template>
  <div class="toast-region" role="status" aria-live="polite" aria-atomic="true">
    <p v-if="toast.message" class="app-toast">
      {{ t(toast.message) }}
    </p>
  </div>
</template>
