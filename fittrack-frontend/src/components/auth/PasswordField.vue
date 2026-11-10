<script setup lang="ts">
import { ref, useId } from 'vue'
import { useI18n } from 'vue-i18n'
defineProps<{ label: string; disabled?: boolean; describedby?: string; invalid?: boolean }>()
const model = defineModel<string>({ required: true })
const visible = ref(false)
const id = useId()
const { t } = useI18n()
</script>
<template>
  <div class="account-field">
    <label :for="id">{{ label }}</label>
    <div class="password-field">
      <input :id="id" v-model="model" :type="visible ? 'text' : 'password'" autocomplete="new-password" required :disabled="disabled" :aria-invalid="invalid" :aria-describedby="describedby">
      <button type="button" :disabled="disabled" :aria-label="t(visible ? 'login.hide' : 'login.show')" :aria-pressed="visible" @click="visible = !visible">
        {{ t(visible ? 'login.hide' : 'login.show') }}
      </button>
    </div>
  </div>
</template>
