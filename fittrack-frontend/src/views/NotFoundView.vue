<script setup lang="ts">
import { useI18n } from 'vue-i18n'
const { t } = useI18n()
</script>
<template>
  <main id="main" class="not-found">
    <p class="eyebrow">
      {{ t('notFound.code') }}
    </p><h1>{{ t('notFound.title') }}</h1><p>{{ t('notFound.description') }}</p><RouterLink class="primary" to="/app">{{ t('notFound.back') }}</RouterLink>
  </main>
</template>
