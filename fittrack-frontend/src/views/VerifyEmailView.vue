<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import AuthLayout from '../layouts/AuthLayout.vue'
import ResendVerification from '../components/auth/ResendVerification.vue'
import { fragmentToken, verifyEmail } from '../api/account'
const { t } = useI18n()
const route = useRoute()
const router = useRouter()
const status = ref('account.verifying')
const failed = ref(false)
onMounted(async () => {
  let token = fragmentToken(route.hash)
  await router.replace({ path: route.path, query: route.query, hash: '' })
  if (!token) { status.value = 'account.tokenInvalid'; failed.value = true; return }
  try { await verifyEmail(token); status.value = 'account.verifySuccess' }
  catch { status.value = 'account.verifyError'; failed.value = true }
  finally { token = '' }
})
</script>
<template>
  <AuthLayout :title="t('account.verifyTitle')" :subtitle="t('account.verifySubtitle')">
    <p :class="failed ? 'error' : 'account-status'" role="status">
      {{ t(status) }}
    </p>
    <ResendVerification v-if="failed" />
    <p class="auth-links">
      <RouterLink to="/login">{{ t('account.backLogin') }}</RouterLink>
    </p>
  </AuthLayout>
</template>
