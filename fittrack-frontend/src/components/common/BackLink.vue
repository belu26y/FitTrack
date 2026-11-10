<script setup lang="ts">
import { useI18n } from 'vue-i18n'
defineProps<{ to: string }>()
const { t } = useI18n()
</script>
<template><RouterLink class="back-link" :to="to"><svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="2" aria-hidden="true"><path d="m14 5-7 7 7 7M7 12h14" /></svg>{{ t('final.back') }}</RouterLink></template>
