<script setup lang="ts">
import { onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import ExerciseVisual from './ExerciseVisual.vue'
import { listExercises, metadata, levels, type Exercise, type ExercisePage, type Metadata } from '../api/exercises'
const props = defineProps<{ suggested?: number[]; selected?: number[]; embedded?: boolean; fixedGroup?: number }>()
const emit = defineEmits<{ select: [exercise: Exercise] }>()
const { t, te, locale } = useI18n()
const filters = reactive({ texto: '', grupo: '', equipamiento: '', dificultad: '', origen: 'TODOS' })
const catalog = ref<Metadata>({ grupos: [], equipamientos: [] })
const result = ref<ExercisePage>(), page = ref(0), loading = ref(false), error = ref(false)
let alive = true, sequence = 0
let searchTimer: ReturnType<typeof setTimeout> | undefined
async function load(reset = true) {
  if (reset) page.value = 0
  const seq = ++sequence; loading.value = true; error.value = false
  try { const data = await listExercises(new URLSearchParams({ ...filters, pagina: String(page.value), tamano: '8' })); if (alive && sequence === seq) result.value = data }
  catch { if (alive && sequence === seq) error.value = true }
  finally { if (alive && sequence === seq) loading.value = false }
}
watch(() => filters.texto, () => { sequence++; clearTimeout(searchTimer); searchTimer = setTimeout(() => { void load() }, 275) })
watch(locale, () => { void load(false) })
onMounted(async () => { const group = props.fixedGroup ?? props.suggested?.[0]; if (group) filters.grupo = String(group); try { catalog.value = await metadata() } catch { error.value = true }; if (alive) void load() })
onUnmounted(() => { alive = false; sequence++; clearTimeout(searchTimer) })
</script>
<template>
  <section class="picker" :aria-label="t('flow.addExercise')" :aria-busy="loading">
    <div class="exercise-filter-grid">
      <label>{{ t('ex.search') }}<input v-model="filters.texto" type="search" maxlength="150" :placeholder="t('ex.search')" @keydown.enter.prevent></label>
      <label v-for="kind in (props.fixedGroup ? ['equipamiento'] as const : ['grupo', 'equipamiento'] as const)" :key="kind">{{ t(kind === 'grupo' ? 'ex.group' : 'ex.equipamientos') }}<select v-model="filters[kind]" @change="load()"><option value="">{{ t('ex.all') }}</option><option v-for="o in (kind === 'grupo' ? catalog.grupos : catalog.equipamientos)" :key="o.id" :value="String(o.id)">{{ o.codigo && te(`ex.options.${o.codigo}`) ? t(`ex.options.${o.codigo}`) : o.nombre }}</option></select></label>
      <label>{{ t('ex.difficulty') }}<select v-model="filters.dificultad" @change="load()"><option value="">{{ t('ex.all') }}</option><option v-for="l in levels" :key="l" :value="l">{{ t(`ex.levels.${l}`) }}</option></select></label>
      <label>{{ t('ex.origin') }}<select v-model="filters.origen" @change="load()"><option value="TODOS">{{ t('ex.all') }}</option><option v-for="o in ['SISTEMA', 'PERSONALIZADO']" :key="o" :value="o">{{ t(`ex.origins.${o}`) }}</option></select></label>
    </div>
    <p v-if="loading" role="status">
      {{ t('ex.loading') }}
    </p><p v-else-if="error" class="error" role="alert">
      {{ t('ex.loadError') }}
    </p>
    <template v-else-if="result">
      <p v-if="!result.total">
        {{ t('ex.empty') }}
      </p><ul class="picker-results">
        <li v-for="e in result.contenido" :key="e.id" :class="{ selected: selected?.includes(e.id) }">
          <ExerciseVisual class="picker-visual" :exercise="e" /><span>{{ e.nombre }} <small>{{ t(`ex.levels.${e.dificultad}`) }}</small></span><button type="button" class="secondary" :aria-label="`${t(selected?.includes(e.id) ? 'round.selected' : 'flow.add')} ${e.nombre}`" :disabled="selected?.includes(e.id)" @click="emit('select', e)">
            {{ selected?.includes(e.id) ? '✓ ' + t('round.selected') : t('flow.add') }}
          </button>
        </li>
      </ul><div class="profile-actions">
        <button type="button" class="secondary" :disabled="page === 0" @click="page--; load(false)">
          {{ t('ex.previous') }}
        </button><span>{{ page + 1 }}</span><button type="button" class="secondary" :disabled="(page + 1) * 8 >= result.total" @click="page++; load(false)">
          {{ t('ex.next') }}
        </button>
      </div>
    </template>
    <RouterLink class="text-button" to="/app/ejercicios">{{ t('flow.catalog') }}</RouterLink>
  </section>
</template>
