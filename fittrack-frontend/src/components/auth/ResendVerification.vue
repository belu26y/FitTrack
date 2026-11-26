<script setup lang="ts">
import { onUnmounted, ref, useId } from 'vue'
import { useI18n } from 'vue-i18n'
import { resendVerification, validEmail } from '../../api/account'
const props = defineProps<{ initialEmail?: string }>()
const { t } = useI18n()
const email = ref(props.initialEmail ?? '')
const loading = ref(false)
const error = ref('')
const done = ref(false)
const remaining = ref(0)
const id = useId()
let timer: ReturnType<typeof setInterval> | undefined
function cooldown() {
  remaining.value = 60
  clearInterval(timer)
  timer = setInterval(() => { remaining.value--; if (remaining.value <= 0) clearInterval(timer) }, 1000)
}
onUnmounted(() => clearInterval(timer))
async function submit() {
  if (loading.value || remaining.value) return
  error.value = ''; done.value = false
  if (!validEmail(email.value)) { error.value = 'account.emailInvalid'; return }
  loading.value = true
  try { await resendVerification(email.value.trim()); done.value = true; cooldown() }
  catch { error.value = 'errors.connection' }
  finally { loading.value = false }
}
</script>
<template>
  <details class="resend">
    <summary>{{ t('account.resend') }}</summary>
    <form novalidate :aria-busy="loading" @submit.prevent="submit">
      <label :for="id">{{ t('login.email') }}</label><input :id="id" v-model="email" type="email" autocomplete="email" maxlength="150" required :disabled="loading" :aria-invalid="!!error" :aria-describedby="error ? `${id}-error` : undefined">
      <p v-if="error" :id="`${id}-error`" class="error" role="alert">
        {{ t(error) }}
      </p>
      <p v-if="done" class="account-status" role="status">
        {{ t('account.resendResult') }}
      </p>
      <button class="secondary" type="submit" :aria-busy="loading" :disabled="loading || remaining > 0">
        {{ t(loading ? 'account.processing' : 'account.resend') }}
      </button>
      <p v-if="remaining" class="session-note">
        {{ t('account.cooldown', { seconds: remaining }) }}
      </p>
    </form>
  </details>
</template>
