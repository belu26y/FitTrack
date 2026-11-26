<script setup lang="ts">
import { useI18n } from 'vue-i18n'
const { t } = useI18n()
</script>

<template>
  <footer class="app-footer">
    <strong>FitTrack</strong>
    <p>{{ t('round.footer') }}</p>
    <slot />
    <small>© {{ new Date().getFullYear() }} FitTrack</small>
  </footer>
</template>
