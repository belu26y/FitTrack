<script setup lang="ts">
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'
import AppLayout from '../layouts/AppLayout.vue'
import TrainingProfilePreferences from '../components/TrainingProfilePreferences.vue'
import TrainingAssessment from '../components/TrainingAssessment.vue'
import GoogleSignIn from '../components/auth/GoogleSignIn.vue'

const { t } = useI18n()
const showGoogleLink = ref(false)
</script>

<template>
  <AppLayout>
    <h1>{{ t('preferences.title') }}</h1>
    <section class="flow-panel">
      <TrainingProfilePreferences />
      <TrainingAssessment />
    </section>
    <section class="flow-panel" aria-labelledby="account-access">
      <h2 id="account-access">
        {{ t('preferences.accountAccess') }}
      </h2>
      <button class="text-button" type="button" :aria-expanded="showGoogleLink" @click="showGoogleLink = !showGoogleLink">
        {{ t('google.link') }}
      </button>
      <GoogleSignIn v-if="showGoogleLink" linking />
    </section>
  </AppLayout>
</template>
