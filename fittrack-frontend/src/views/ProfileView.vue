<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import TrainingProfilePreferences from '../components/TrainingProfilePreferences.vue'
import TrainingAssessment from '../components/TrainingAssessment.vue'
import AppLayout from '../layouts/AppLayout.vue'
import GoogleSignIn from '../components/auth/GoogleSignIn.vue'
import { ApiError } from '../api/client'
import { getGoals, localDate, profileErrors, profileGenders } from '../api/profile'
import { useProfileStore } from '../stores/profile'
import { useToastStore } from '../stores/toast'
import type { Goal, ProfileInput } from '../types/profile'
const { t, te } = useI18n()
const store = useProfileStore()
const toast = useToastStore()
const router = useRouter()
const goals = ref<Goal[]>([])
const ready = ref(false)
const loadError = ref(false)
const submitted = ref(false)
const error = ref('')
const result = ref<HTMLElement | null>(null)
const showGoogleLink = ref(false)
let alive = true
const form = reactive<ProfileInput>({ nombre: '', apellidos: '', nombreUsuario: '', fechaNacimiento: '', estaturaCm: null, pesoKg: null, nivelExperiencia: null, disponibilidadSemanal: null, idsObjetivos: [], genero: null })
const personalFields = ['nombre', 'apellidos', 'nombreUsuario', 'fechaNacimiento'] as const
const levels = ['PRINCIPIANTE', 'INTERMEDIO', 'AVANZADO']
const minimumDate = new Date(); minimumDate.setFullYear(minimumDate.getFullYear() - 120)
const errors = computed(() => submitted.value ? profileErrors(form) : {})
function goalName(goal: Goal) { const key = `profile.goals.${goal.nombre}`; return te(key) ? t(key) : goal.nombre }
async function load() {
  ready.value = false; loadError.value = false
  try {
    const [, catalog] = await Promise.all([store.load(), getGoals()])
    if (!alive) return
    if (store.error || !store.profile) { loadError.value = true; return }
    const p = store.profile
    Object.assign(form, { nombre: p.nombre ?? '', apellidos: p.apellidos ?? '', nombreUsuario: p.nombreUsuario ?? '', fechaNacimiento: p.fechaNacimiento ?? '', estaturaCm: p.estaturaCm, pesoKg: p.pesoKg, nivelExperiencia: p.nivelExperiencia, disponibilidadSemanal: p.disponibilidadSemanal, idsObjetivos: p.objetivos.map(goal => goal.idObjetivo), genero: profileGenders.includes(p.genero ?? '') ? p.genero : null })
    goals.value = catalog; ready.value = true
  } catch { if (alive) loadError.value = true }
}
async function submit() {
  if (store.saving) return
  submitted.value = true; error.value = ''
  const first = Object.keys(profileErrors(form))[0]
  if (first) { await nextTick(); document.getElementById(`profile-${first}`)?.focus(); return }
  try {
    const saved = await store.save({ ...form, nombre: form.nombre.trim(), apellidos: form.apellidos.trim(), nombreUsuario: form.nombreUsuario.trim() })
    if (alive && saved) {
      await router.push('/app')
      await nextTick()
      if (router.currentRoute.value.path === '/app') toast.show('profile.savedToast')
      return
    }
  } catch (cause) { if (alive) error.value = cause instanceof ApiError && cause.status === 409 ? 'profile.aliasTaken' : cause instanceof ApiError && cause.status === 400 ? 'profile.invalid' : 'profile.saveError' }
  if (alive) { await nextTick(); result.value?.focus() }
}
async function later() { store.deferred = true; await router.push('/app') }
onMounted(() => { void load() })
onUnmounted(() => { alive = false })
</script>
<template>
  <AppLayout>
    <section class="dashboard-heading">
      <div>
        <p class="eyebrow">
          {{ t('profile.eyebrow') }}
        </p><h1>{{ t('profile.title') }}</h1><p>{{ t('profile.intro') }}</p>
      </div>
    </section>
    <p v-if="loadError" class="error" role="alert">
      {{ t('profile.loadError') }} <button class="text-button" @click="load">
        {{ t('profile.retry') }}
      </button>
    </p>
    <p v-else-if="!ready" role="status">
      {{ t('profile.loading') }}
    </p>
    <form v-else class="profile-form" novalidate :aria-busy="store.saving" @submit.prevent="submit">
      <p class="profile-note">
        {{ t('profile.requiredNote') }}
      </p>
      <fieldset :disabled="store.saving">
        <legend>{{ t('profile.personal') }}</legend>
        <div class="profile-grid">
          <div v-for="field in personalFields" :key="field" class="profile-field">
            <label :for="`profile-${field}`">{{ t(`profile.fields.${field}`) }}</label>
            <input :id="`profile-${field}`" v-model="form[field]" :type="field === 'fechaNacimiento' ? 'date' : 'text'" :maxlength="field === 'nombreUsuario' ? 30 : 100" :autocomplete="field === 'nombre' ? 'given-name' : field === 'apellidos' ? 'family-name' : field === 'nombreUsuario' ? 'nickname' : 'bday'" :min="field === 'fechaNacimiento' ? localDate(minimumDate) : undefined" :max="field === 'fechaNacimiento' ? localDate() : undefined" required :aria-invalid="!!errors[field]" :aria-describedby="errors[field] ? `error-${field}` : field === 'nombreUsuario' ? 'alias-help' : undefined">
            <small v-if="field === 'nombreUsuario'" id="alias-help">{{ t('profile.aliasHelp') }}</small>
            <small v-if="errors[field]" :id="`error-${field}`" class="error">{{ t(errors[field]!) }}</small>
          </div>
          <div class="profile-field">
            <label for="profile-genero">{{ t('profile.fields.genero') }}</label>
            <select id="profile-genero" v-model="form.genero" required :aria-invalid="!!errors.genero" :aria-describedby="errors.genero ? 'gender-help error-genero' : 'gender-help'">
              <option :value="null" disabled>
                {{ t('profile.genderPlaceholder') }}
              </option>
              <option v-for="gender in profileGenders" :key="gender" :value="gender">
                {{ t(`profile.genders.${gender}`) }}
              </option>
            </select>
            <small id="gender-help">{{ t('profile.genderHelp') }}</small>
            <small v-if="errors.genero" id="error-genero" class="error">{{ t(errors.genero) }}</small>
          </div>
          <div class="profile-field">
            <label for="profile-email">{{ t('profile.email') }}</label>
            <input id="profile-email" :value="store.profile?.identidad.correo" type="email" readonly autocomplete="email" aria-describedby="email-help">
            <small id="email-help">{{ t('profile.emailHelp') }}</small>
          </div>
        </div>
      </fieldset>
      <fieldset :disabled="store.saving">
        <legend>{{ t('profile.physical') }}</legend>
        <div class="profile-grid">
          <div v-for="field in (['pesoKg', 'estaturaCm'] as const)" :key="field" class="profile-field">
            <label :for="`profile-${field}`">{{ t(`profile.fields.${field}`) }}</label>
            <input :id="`profile-${field}`" v-model.number="form[field]" type="number" inputmode="decimal" step="0.01" :min="field === 'pesoKg' ? 1 : 50" :max="field === 'pesoKg' ? 500 : 300" required :aria-invalid="!!errors[field]" :aria-describedby="errors[field] ? `error-${field}` : undefined">
            <small v-if="errors[field]" :id="`error-${field}`" class="error">{{ t(errors[field]!) }}</small>
          </div>
          <div class="profile-field">
            <label for="profile-nivelExperiencia">{{ t('profile.fields.nivelExperiencia') }}</label>
            <select id="profile-nivelExperiencia" v-model="form.nivelExperiencia" required :aria-invalid="!!errors.nivelExperiencia" :aria-describedby="errors.nivelExperiencia ? 'error-nivelExperiencia' : undefined">
              <option :value="null" disabled>
                {{ t('profile.choose') }}
              </option>
              <option v-for="level in levels" :key="level" :value="level">
                {{ t(`profile.levels.${level}`) }}
              </option>
            </select>
            <small v-if="errors.nivelExperiencia" id="error-nivelExperiencia" class="error">{{ t(errors.nivelExperiencia) }}</small>
          </div>
        </div>
      </fieldset>
      <fieldset :disabled="store.saving">
        <legend>{{ t('profile.objectives') }}</legend>
        <div class="profile-grid">
          <div class="profile-field profile-goals-field">
            <span id="goals-label">{{ t('profile.fields.idsObjetivos') }}</span>
            <p id="goals-help" class="profile-note">
              {{ t('profile.goalsHelp') }}
            </p>
            <div id="profile-idsObjetivos" class="goal-choices" role="group" tabindex="-1" aria-labelledby="goals-label" :aria-invalid="!!errors.idsObjetivos" :aria-describedby="errors.idsObjetivos ? 'goals-help error-idsObjetivos' : 'goals-help'">
              <label v-for="goal in goals" :key="goal.idObjetivo" class="goal-choice" :class="{ selected: form.idsObjetivos.includes(goal.idObjetivo) }">
                <input v-model="form.idsObjetivos" type="checkbox" :value="goal.idObjetivo">
                <span>{{ goalName(goal) }}</span>
              </label>
            </div>
            <small v-if="errors.idsObjetivos" id="error-idsObjetivos" class="error">{{ t(errors.idsObjetivos) }}</small>
          </div>
          <div class="profile-field">
            <label for="profile-disponibilidadSemanal">{{ t('profile.fields.disponibilidadSemanal') }}</label>
            <select id="profile-disponibilidadSemanal" v-model="form.disponibilidadSemanal" required :aria-invalid="!!errors.disponibilidadSemanal" :aria-describedby="errors.disponibilidadSemanal ? 'error-disponibilidadSemanal' : undefined">
              <option :value="null" disabled>
                {{ t('profile.choose') }}
              </option>
              <option v-for="days in 7" :key="days" :value="days">
                {{ t('profile.days', { count: days }) }}
              </option>
            </select>
            <small v-if="errors.disponibilidadSemanal" id="error-disponibilidadSemanal" class="error">{{ t(errors.disponibilidadSemanal) }}</small>
          </div>
        </div>
      </fieldset>
      <p v-if="error" ref="result" tabindex="-1" class="error" role="alert">
        {{ t(error) }}
      </p>
      <div class="profile-actions">
        <button class="primary" type="submit" :disabled="store.saving">
          {{ t(store.saving ? 'profile.saving' : 'profile.save') }}
        </button>
        <button class="text-button" type="button" :disabled="store.saving" @click="later">
          {{ t(store.completeForWeb ? 'profile.back' : 'profile.later') }}
        </button>
      </div>
    </form>
    <TrainingProfilePreferences v-if="ready" />
    <TrainingAssessment v-if="ready" />
    <section>
      <button class="text-button" type="button" :aria-expanded="showGoogleLink" @click="showGoogleLink = !showGoogleLink">
        {{ t('google.link') }}
      </button>
      <GoogleSignIn v-if="showGoogleLink" linking />
    </section>
  </AppLayout>
</template>
