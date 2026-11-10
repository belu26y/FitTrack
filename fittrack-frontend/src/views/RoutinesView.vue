<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { getProfile } from '../api/profile'
import AppLayout from '../layouts/AppLayout.vue'
import { archiveRoutine, canonicalDays, emptyDays, getPlan, getRoutines, savePlan, type Plan, type RoutineSummary } from '../api/training'
const { t } = useI18n()
const routines = ref<RoutineSummary[]>([]), plan = ref<Plan>({ dias: emptyDays() })
const loading = ref(true), error = ref(''), saving = ref(false), confirm = ref<number>(), saved = ref(false)
const goalsReady = ref(false), hasGoals = ref(false)
async function loadGoals() { try { const profile = await getProfile(); if (alive) { hasGoals.value = profile.objetivos.length > 0; goalsReady.value = true } } catch { if (alive) goalsReady.value = false } }
let alive = true
async function load() {
  loading.value = true; error.value = ''
  try { const [r, p] = await Promise.all([getRoutines(), getPlan()]); if (alive) { routines.value = r; plan.value = { ...p, dias: canonicalDays(p) } } }
  catch { if (alive) error.value = 'flow.loadError' }
  finally { if (alive) loading.value = false }
}
async function save() {
  saving.value = true; error.value = ''; saved.value = false
  try { const savedPlan = await savePlan({ nombre: plan.value.nombre || t('flow.weeklyPlan'), dias: plan.value.dias.map(d => ({ ...d, descanso: d.idRutina === null })) }); plan.value = { ...savedPlan, dias: canonicalDays(savedPlan) }; saved.value = true }
  catch { error.value = 'flow.saveError' }
  finally { saving.value = false }
}
async function archive() {
  if (!confirm.value) return
  saving.value = true
  try { await archiveRoutine(confirm.value); confirm.value = undefined; await load() } catch { error.value = 'flow.saveError' }
  finally { saving.value = false }
}
onMounted(() => { void load(); void loadGoals() }); onUnmounted(() => { alive = false })
</script>
<template>
  <AppLayout>
    <section class="dashboard-heading">
      <div>
        <p class="eyebrow">
          FITTRACK
        </p><h1>{{ t('flow.routines') }}</h1><p>{{ t('flow.routinesIntro') }}</p>
      </div><div class="profile-actions">
        <RouterLink class="primary exercise-action" to="/app/rutinas/nueva">{{ t('flow.newRoutine') }}</RouterLink><RouterLink v-if="goalsReady && hasGoals" class="secondary exercise-action" to="/app/rutinas/generar-ia">{{ t('round.generateIa') }}</RouterLink><button v-else class="secondary" disabled>
          {{ t('round.generateIa') }}
        </button>
      </div>
    </section>
    <p v-if="goalsReady && !hasGoals" class="profile-note">
      {{ t('round.goalsRequired') }} <RouterLink to="/app/perfil">{{ t('round.goProfile') }}</RouterLink>
    </p><p v-else-if="!goalsReady" class="profile-note">
      {{ t('round.checkingGoals') }}
    </p>
    <p v-if="error" class="error" role="alert">
      {{ t(error) }} <button class="text-button" @click="load">
        {{ t('ex.retry') }}
      </button>
    </p><p v-if="loading" role="status">
      {{ t('ex.loading') }}
    </p>
    <template v-else>
      <section class="flow-panel">
        <h2>{{ t('flow.weeklyPlan') }}</h2><form @submit.prevent="save">
          <div class="week-grid">
            <label v-for="d in plan.dias" :key="d.dia">{{ t(`flow.days.${d.dia}`) }}<select v-model="d.idRutina" :disabled="saving"><option :value="null">{{ t('flow.rest') }}</option><option v-for="r in routines" :key="r.id" :value="r.id">{{ r.nombre }}</option></select></label>
          </div><button class="primary" :disabled="saving">
            {{ t('flow.savePlan') }}
          </button><p v-if="saved" role="status">
            {{ t('flow.saved') }}
          </p>
        </form>
      </section>
      <p v-if="!routines.length" class="flow-panel">
        {{ t('flow.noRoutines') }}
      </p><div class="exercise-grid">
        <article v-for="r in routines" :key="r.id" class="flow-panel">
          <h2>{{ r.nombre }}</h2><p>{{ r.musculos }}</p><p>{{ t('flow.exerciseCount', { count: r.cantidad }) }}</p><p>{{ r.dias.split(', ').filter(Boolean).map(d => t(`flow.days.${d}`)).join(', ') || t('flow.unassigned') }}</p><div class="profile-actions">
            <RouterLink :to="`/app/rutinas/${r.id}`">{{ t('ex.edit') }}</RouterLink><button class="text-button" @click="confirm = r.id">
              {{ t('flow.archive') }}
            </button>
          </div>
        </article>
      </div>
      <section v-if="confirm" class="flow-panel" role="group" :aria-label="t('flow.archive')">
        <p>{{ t('flow.archiveWarning') }}</p><button class="primary" :disabled="saving" @click="archive">
          {{ t('ex.confirm') }}
        </button> <button class="secondary" @click="confirm = undefined">
          {{ t('ex.cancel') }}
        </button>
      </section>
      <RouterLink class="text-button" to="/app/ejercicios">{{ t('flow.catalog') }}</RouterLink>
    </template>
  </AppLayout>
</template>
