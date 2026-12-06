<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import AppLayout from '../layouts/AppLayout.vue'
import { useToastStore } from '../stores/toast'
import { useMlReadiness } from '../api/mlReadiness'
import { archiveRoutine, canonicalDays, emptyDays, getPlan, getRoutines, savePlan, type Plan, type RoutineSummary } from '../api/training'
const { t } = useI18n()
const toast = useToastStore()
const routines = ref<RoutineSummary[]>([]), plan = ref<Plan>({ dias: emptyDays() })
const loading = ref(true), error = ref(''), saving = ref<false | 'plan' | 'archive'>(false), confirm = ref<number>()
let alive = true
async function load() {
  loading.value = true; error.value = ''
  try { const [r, p] = await Promise.all([getRoutines(), getPlan()]); if (alive) { routines.value = r; plan.value = { ...p, dias: canonicalDays(p) } } }
  catch { if (alive) error.value = 'flow.loadError' }
  finally { if (alive) loading.value = false }
}
async function save() {
  if (saving.value) return
  saving.value = 'plan'; error.value = ''
  if (toast.message === 'flow.saved') toast.clear()
  try {
    const savedPlan = await savePlan({ nombre: plan.value.nombre || t('flow.weeklyPlan'), dias: plan.value.dias.map(d => ({ ...d, descanso: d.idRutina === null })) })
    plan.value = { ...savedPlan, dias: canonicalDays(savedPlan) }
    if (alive) toast.show('flow.saved', 3000)
  }
  catch { error.value = 'flow.saveError' }
  finally { saving.value = false }
}
async function archive() {
  if (!confirm.value || saving.value) return
  saving.value = 'archive'
  try { await archiveRoutine(confirm.value); confirm.value = undefined; await load() } catch { error.value = 'flow.saveError' }
  finally { saving.value = false }
}
const ml = useMlReadiness()
onMounted(() => { void load(); ml.start() }); onUnmounted(() => { alive = false })
</script>
<template>
  <AppLayout>
    <section class="dashboard-heading">
      <div>
        <p class="eyebrow">
          FITTRACK
        </p><h1>{{ t('flow.routines') }}</h1><p>{{ t('flow.routinesIntro') }}</p>
      </div><div class="profile-actions">
        <RouterLink class="primary exercise-action" to="/app/rutinas/nueva">{{ t('flow.newRoutine') }}</RouterLink><RouterLink class="secondary exercise-action" to="/app/rutinas/generar-ia">{{ t('round.generateIa') }}</RouterLink>
      </div>
    </section>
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
            <label v-for="d in plan.dias" :key="d.dia">{{ t(`flow.days.${d.dia}`) }}<select v-model="d.idRutina" :disabled="!!saving || d.dia === plan.diaBloqueado"><option :value="null">{{ t('flow.rest') }}</option><option v-for="r in routines" :key="r.id" :value="r.id">{{ r.nombre }}</option></select><small v-if="d.dia === plan.diaBloqueado">{{ t('flow.todayStates.COMPLETADO') }}</small></label>
          </div><button class="primary plan-save" :disabled="!!saving" :aria-busy="saving === 'plan'">
            {{ t(saving === 'plan' ? 'ex.saving' : 'flow.savePlan') }}
          </button>
          <span class="sr-only" role="status">{{ saving === 'plan' ? t('ex.saving') : '' }}</span>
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
        <p>{{ t('flow.archiveWarning') }}</p><button class="primary" :disabled="!!saving" :aria-busy="saving === 'archive'" @click="archive">
          {{ t('ex.confirm') }}
        </button> <button class="secondary" @click="confirm = undefined">
          {{ t('ex.cancel') }}
        </button>
      </section>
    </template>
  </AppLayout>
</template>
