<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute, useRouter } from 'vue-router'
import ExerciseVisual from '../components/ExerciseVisual.vue'
import BackLink from '../components/common/BackLink.vue'
import AppLayout from '../layouts/AppLayout.vue'
import ExerciseForm from '../components/ExerciseForm.vue'
import { useToastStore } from '../stores/toast'
import { ApiError } from '../api/client'
import { archiveExercise, getExercise, metadata, type Exercise, type Metadata, type Option } from '../api/exercises'
const { t, te, locale } = useI18n()
const route = useRoute(), router = useRouter(), toast = useToastStore()
const exercise = ref<Exercise>(), catalog = ref<Metadata>(), editing = ref(false), confirming = ref(false)
const loading = ref(true), saving = ref(false), error = ref('')
let sequence = 0, alive = true
function name(o: Option) { return o.codigo && te(`ex.options.${o.codigo}`) ? t(`ex.options.${o.codigo}`) : o.nombre }
const customEquipment = computed(() => {
  const customName = exercise.value?.otroEquipamiento?.trim()
  const other = exercise.value?.equipamientos.find(option => option.codigo === 'OTRO')
  return customName && other ? `${name(other)} (${customName})` : ''
})
async function load() {
  const current = ++sequence; loading.value = true; error.value = ''; exercise.value = undefined; catalog.value = undefined; editing.value = false; confirming.value = false
  try {
    if (route.name === 'exercise-new') {
      const data = await metadata(); if (alive && sequence === current) { catalog.value = data; editing.value = true }
    } else {
      const data = await getExercise(String(route.params.id)); if (alive && sequence === current) exercise.value = data
    }
  } catch (e) { if (alive && sequence === current) error.value = e instanceof ApiError && e.status === 404 ? 'ex.notFound' : 'ex.loadError' }
  finally { if (alive && sequence === current) loading.value = false }
}
async function edit() {
  error.value = ''; saving.value = true
  try { const data = await metadata(); if (alive) { catalog.value = data; editing.value = true } }
  catch { if (alive) error.value = 'ex.loadError' }
  finally { saving.value = false }
}
async function saved(value: Exercise) {
  exercise.value = value; editing.value = false
  try {
    const failure = await router.replace(`/app/ejercicios/${value.id}`)
    if (failure) throw new Error('Navigation failed')
    await nextTick(); document.querySelector<HTMLElement>('.exercise-detail h1')?.focus()
    toast.show('exerciseSave.success')
  } catch { error.value = 'exerciseSave.navigation'; toast.show('exerciseSave.navigation') }
}
async function cancel() { if (exercise.value) editing.value = false; else await router.push('/app/ejercicios') }
async function archive() {
  if (!exercise.value || saving.value) return
  saving.value = true; error.value = ''
  try { await archiveExercise(exercise.value.id); if (alive) await router.push('/app/ejercicios') }
  catch { if (alive) error.value = 'ex.saveError' }
  finally { saving.value = false }
}
watch(locale, () => { if (!editing.value) void load() })
watch(() => route.fullPath, load, { immediate: true })
onUnmounted(() => { alive = false; sequence++ })
</script>
<template>
  <AppLayout>
    <BackLink to="/app/ejercicios" />
    <p v-if="loading" role="status">
      {{ t('ex.loading') }}
    </p>
    <p v-if="error" class="error" role="alert">
      {{ t(error) }} <button v-if="!exercise" class="text-button" @click="load">
        {{ t('ex.retry') }}
      </button>
    </p>
    <h1 v-if="!loading && editing && !exercise">
      {{ t('ex.create') }}
    </h1>
    <ExerciseForm v-if="!loading && editing && catalog" :key="exercise?.id ?? 'new'" :catalog="catalog" :exercise="exercise" @saved="saved" @cancel="cancel" />
    <article v-else-if="!loading && exercise" class="exercise-detail">
      <p class="eyebrow">
        {{ t(`ex.origins.${exercise.origen}`) }}
      </p><h1 tabindex="-1">
        {{ exercise.nombre }}
      </h1><span class="exercise-level">{{ t(`ex.levels.${exercise.dificultad}`) }}</span>
      <div class="exercise-detail-media">
        <ExerciseVisual class="exercise-detail-visual" :exercise="exercise" />
      </div>
      <details v-if="exercise.multimedia.some(m => m.recursoUrl.startsWith('https://'))" class="tech-resources">
        <summary>{{ t('final.techResources') }}</summary><ul>
          <li v-for="(m, i) in exercise.multimedia.filter(m => m.recursoUrl.startsWith('https://'))" :key="i">
            <a :href="m.recursoUrl" target="_blank" rel="noopener noreferrer">{{ m.descripcion || t('final.reference') }} ({{ m.tipo === 'VIDEO' ? t('blocking.video') : m.tipo === 'IMAGEN' ? t('ex.image') : 'GIF' }})</a>
          </li>
        </ul>
      </details>
      <h2>{{ t('ex.descripcion') }}</h2><p>{{ exercise.descripcion || t('ex.noDescription') }}</p>
      <p v-if="customEquipment">
        {{ t('ex.descriptionEquipment', { equipment: customEquipment }) }}
      </p>
      <h2>{{ t('ex.instrucciones') }}</h2><p class="exercise-instructions">
        {{ exercise.instrucciones || t('ex.noInstructions') }}
      </p>
      <dl>
        <template v-for="kind in (['principales', 'secundarios', 'equipamientos'] as const)" :key="kind">
          <dt>{{ t(`ex.${kind}`) }}</dt><dd>{{ exercise[kind].map(option => kind === 'equipamientos' && option.codigo === 'OTRO' && customEquipment ? customEquipment : name(option)).join(', ') || t('ex.none') }}</dd>
        </template>
      </dl>
      <div v-if="exercise.editable" class="profile-actions">
        <button class="primary" :disabled="saving" @click="edit">
          {{ t('ex.edit') }}
        </button><button class="secondary" :disabled="saving" @click="confirming = true">
          {{ t('ex.archive') }}
        </button>
      </div>
      <div v-if="confirming" class="profile-invitation" role="group" :aria-label="t('ex.archive')">
        <p>{{ t('ex.confirmArchive') }}</p><div class="profile-actions">
          <button class="primary" :aria-busy="saving" :disabled="saving" @click="archive">
            {{ t('ex.confirm') }}
          </button><button class="secondary" :disabled="saving" @click="confirming = false">
            {{ t('ex.cancel') }}
          </button>
        </div>
      </div>
    </article>
  </AppLayout>
</template>

<style scoped>
@media (max-width: 900px) { :deep(.toast-region) { bottom:calc(84px + env(safe-area-inset-bottom)); } }
</style>
