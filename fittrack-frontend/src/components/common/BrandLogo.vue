<script setup lang="ts">
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'
const { t } = useI18n()
import logo from '../../assets/brand/fittrack-logo.png'
const failed = ref(false)
</script>
<template>
  <span class="brand-logo">
    <img v-if="!failed" :src="logo" :alt="t('common.brand')" @error="failed = true">
    <span v-else class="brand-wordmark">{{ t('common.brand') }}</span>
  </span>
</template>
