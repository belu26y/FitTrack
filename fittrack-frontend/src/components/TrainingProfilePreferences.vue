<script setup lang="ts">
import { ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { metadata, type Metadata } from '../api/exercises'
import { useAuthStore } from '../stores/auth'

type Preferences = { inicioGradual: boolean; limitarEquipo: boolean; equipos: number[] }
const route = '/api/v1/perfil/web/entrenamiento'
const { t, te } = useI18n()
const auth = useAuthStore()
const preferences = ref<Preferences>()
const equipment = ref<Metadata['equipamientos']>([])
const busy = ref(false)
const message = ref('')
async function load() {
  if (preferences.value || busy.value) return
  busy.value = true
  message.value = ''
  try {
    const [stored, catalog] = await Promise.all([auth.authorized<Preferences>(route), metadata()])
    preferences.value = stored
    equipment.value = catalog.equipamientos.filter(e => e.codigo !== 'CORPORAL')
  } catch {
    message.value = 'loadError'
  } finally { busy.value = false }
}
async function save() {
  if (!preferences.value || busy.value) return
  busy.value = true
  message.value = ''
  try {
    preferences.value = await auth.authorized<Preferences>(route, {
      method: 'PUT', body: JSON.stringify(preferences.value),
    })
    message.value = 'savedToast'
  } catch {
    message.value = 'saveError'
  } finally { busy.value = false }
}
</script>

<template>
  <details @toggle="($event.target as HTMLDetailsElement).open && load()">
    <summary>{{ t('profile.trainingPreferences') }}</summary>
    <form v-if="preferences" @submit.prevent="save">
      <fieldset :disabled="busy">
        <legend>{{ t('profile.trainingPreferences') }}</legend>
        <p>{{ t('profile.trainingPreferencesHelp') }}</p>
        <label><input v-model="preferences.inicioGradual" type="checkbox"> {{ t('profile.gradualTraining') }}</label>
        <label><input v-model="preferences.limitarEquipo" type="checkbox"> {{ t('profile.limitEquipment') }}</label>
        <fieldset v-if="preferences.limitarEquipo">
          <legend>{{ t('profile.availableEquipment') }}</legend>
          <p>{{ t('profile.equipmentHelp') }}</p>
          <label v-for="item in equipment" :key="item.id">
            <input v-model="preferences.equipos" type="checkbox" :value="item.id">
            {{ item.codigo && te(`ex.options.${item.codigo}`) ? t(`ex.options.${item.codigo}`) : item.nombre }}
          </label>
        </fieldset>
        <button class="secondary" type="submit">
          {{ t('profile.save') }}
        </button>
      </fieldset>
    </form>
    <button v-else-if="message === 'loadError'" type="button" class="secondary" @click="load">
      {{ t('profile.retry') }}
    </button>
    <p v-if="message" role="status">
      {{ t(`profile.${message}`) }}
    </p>
  </details>
</template>

<style scoped>
details { margin-block: 1rem; }
summary { cursor: pointer; }
label { display: flex; align-items: center; gap: .6rem; margin-block: .4rem; min-height: 44px; }
input[type="checkbox"] { width: 1.25rem; height: 1.25rem; min-height: 0; flex: 0 0 auto; margin: 0; }
fieldset { margin-block: .6rem; }
</style>
