<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { ApiError, post } from '../api/client'
import { useAuthStore } from '../stores/auth'

interface Profile { nombre: string | null; apellidos: string | null; correo: string; correoPendiente: boolean }
const { t } = useI18n()
const auth = useAuthStore()
const endpoint = '/api/v1/admin/perfil'
const profile = ref<Profile>()
const name = ref(''), surname = ref(''), email = ref(''), password = ref(''), code = ref('')
const busy = ref(false), pending = ref(''), message = ref(''), error = ref('')
const changedEmail = computed(() => email.value.trim().toLowerCase() !== profile.value?.correo)

async function load() {
  busy.value = true
  error.value = ''
  try {
    profile.value = await auth.authorized<Profile>(endpoint)
    name.value = profile.value.nombre ?? ''
    surname.value = profile.value.apellidos ?? ''
    email.value = profile.value.correo
  } catch { error.value = 'admin.loadError' }
  finally { busy.value = false }
}
onMounted(load)

function errorKey(cause: unknown, confirmation = false) {
  if (cause instanceof ApiError) {
    if (cause.status === 409) return 'admin.profileEmailTaken'
    if (cause.status === 429) return 'admin.profileWait'
    if (cause.status === 403) return 'admin.profilePasswordError'
    if (cause.status === 400 && confirmation) return 'admin.profileCodeError'
    if (cause.status === 503) return 'admin.profileMailError'
  }
  return 'admin.profileSaveError'
}

async function save() {
  if (busy.value) return
  busy.value = true
  error.value = ''; message.value = ''
  const destination = email.value.trim().toLowerCase()
  try {
    profile.value = await auth.authorized<Profile>(endpoint, {
      ...post({ nombre: name.value.trim(), apellidos: surname.value.trim(), correo: destination, ...(changedEmail.value ? { contrasena: password.value } : {}) }),
      method: 'PUT',
    })
    name.value = profile.value.nombre ?? ''
    surname.value = profile.value.apellidos ?? ''
    pending.value = profile.value.correoPendiente ? destination : ''
    code.value = ''
    message.value = pending.value ? 'admin.profilePending' : 'admin.profileSaved'
  } catch (cause) { error.value = errorKey(cause) }
  finally { password.value = ''; busy.value = false }
}

async function confirmEmail() {
  if (busy.value) return
  busy.value = true
  error.value = ''; message.value = ''
  try {
    profile.value = await auth.authorized<Profile>(endpoint + '/confirmar-correo', post({ codigo: code.value.trim() }))
    email.value = profile.value.correo
    pending.value = ''; code.value = ''
    message.value = 'admin.profileEmailSaved'
    await auth.fetchCurrentUser()
  } catch (cause) { error.value = errorKey(cause, true) }
  finally { busy.value = false }
}
</script>

<template>
  <section class="flow-panel">
    <h2>{{ t('admin.myProfile') }}</h2>
    <p v-if="error" class="error" role="alert">{{ t(error) }}</p>
    <p v-if="message" role="status">{{ t(message, { email: pending }) }}</p>
    <button v-if="!profile && error" type="button" class="secondary" @click="load">{{ t('ex.retry') }}</button>
    <p v-else-if="!profile" role="status">{{ t('ex.loading') }}</p>
    <form v-else class="admin-profile" @submit.prevent="save">
      <fieldset>
        <legend>{{ t('admin.profileName') }}</legend>
        <label for="admin-profile-name">{{ t('admin.profileGivenName') }}</label>
        <input id="admin-profile-name" v-model="name" required maxlength="100" autocomplete="given-name" :disabled="busy">
        <label for="admin-profile-surname">{{ t('admin.profileSurname') }}</label>
        <input id="admin-profile-surname" v-model="surname" maxlength="100" autocomplete="family-name" :disabled="busy">
      </fieldset>
      <label for="admin-profile-email">{{ t('admin.profileEmail') }}</label>
      <input id="admin-profile-email" v-model="email" required type="email" maxlength="150" autocomplete="email" :disabled="busy">
      <template v-if="changedEmail">
        <p>{{ t('admin.profileVerification') }}</p>
        <label for="admin-profile-password">{{ t('admin.profilePassword') }}</label>
        <input id="admin-profile-password" v-model="password" required type="password" maxlength="256" autocomplete="current-password" :disabled="busy">
      </template>
      <button class="primary" :disabled="busy || !name.trim()" :aria-busy="busy">{{ t('admin.profileSave') }}</button>
    </form>
    <form v-if="pending" class="admin-profile confirmation" @submit.prevent="confirmEmail">
      <label for="admin-profile-code">{{ t('admin.profileCode') }}</label>
      <input id="admin-profile-code" v-model="code" required maxlength="2048" autocomplete="one-time-code" :disabled="busy">
      <button class="secondary" :disabled="busy">{{ t('admin.profileConfirm') }}</button>
    </form>
  </section>
</template>

<style scoped>
.admin-profile { display: grid; gap: .6rem; max-width: 34rem; }
.admin-profile fieldset { display: grid; gap: .6rem; padding: 0; border: 0; min-width: 0; }
.admin-profile button { justify-self: start; }
.admin-profile p { margin-block: 0; }
.confirmation { margin-top: 1.25rem; }
</style>
