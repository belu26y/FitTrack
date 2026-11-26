<script setup lang="ts">
import { computed, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import ExerciseVisual from '../components/ExerciseVisual.vue'
import AppLayout from '../layouts/AppLayout.vue'
import { levels, listExercises, metadata, type ExercisePage, type Metadata, type Option } from '../api/exercises'
const { t, te, locale } = useI18n()
const filters = reactive({ texto: '', grupo: '', equipamiento: '', dificultad: '', origen: 'TODOS' })
const catalog = ref<Metadata>({ grupos: [], equipamientos: [] })
const result = ref<ExercisePage>({ contenido: [], total: 0, pagina: 0, tamano: 12 })
const loading = ref(true), error = ref(false), metaError = ref(false), page = ref(0)
let sequence = 0, alive = true
let searchTimer: ReturnType<typeof setTimeout> | undefined
const pages = computed(() => Math.max(1, Math.ceil(result.value.total / 12)))
function name(option: Option) { return option.codigo && te(`ex.options.${option.codigo}`) ? t(`ex.options.${option.codigo}`) : option.nombre }
async function load(reset = false) {
  if (reset) page.value = 0
  const current = ++sequence; loading.value = true; error.value = false
  const params = new URLSearchParams({ pagina: String(page.value), tamano: '12' })
  Object.entries(filters).forEach(([key, value]) => { if (value) params.set(key, value) })
  try { const data = await listExercises(params); if (alive && sequence === current) result.value = data }
  catch { if (alive && sequence === current) error.value = true }
  finally { if (alive && sequence === current) loading.value = false }
}
async function loadMetadata() {
  metaError.value = false
  try { const data = await metadata(); if (alive) catalog.value = data }
  catch { if (alive) metaError.value = true }
}
function clear() { Object.assign(filters, { texto: '', grupo: '', equipamiento: '', dificultad: '', origen: 'TODOS' }); void load(true) }
function turn(delta: number) { page.value += delta; void load() }
watch(() => filters.texto, () => { sequence++; clearTimeout(searchTimer); searchTimer = setTimeout(() => { void load(true) }, 275) })
watch(locale, () => { void load() })
onMounted(() => { void loadMetadata(); void load() })
onUnmounted(() => { alive = false; sequence++; clearTimeout(searchTimer) })
</script>
<template>
  <AppLayout>
    <section class="dashboard-heading">
      <div>
        <p class="eyebrow">
          FITTRACK
        </p><h1>{{ t('round.catalogTitle') }}</h1><p>{{ t('ex.intro') }}</p>
      </div><RouterLink class="primary exercise-action" to="/app/ejercicios/nuevo">{{ t('ex.create') }}</RouterLink>
    </section>
    <form class="exercise-filters" @submit.prevent="load(true)">
      <div class="profile-field exercise-search">
        <label for="exercise-search">{{ t('ex.search') }}</label><input id="exercise-search" v-model="filters.texto" type="search" maxlength="150" :placeholder="t('ex.search')">
      </div>
      <details open>
        <summary>{{ t('ex.filters') }}</summary><div class="exercise-filter-grid">
          <div class="profile-field">
            <label for="filter-group">{{ t('ex.group') }}</label><select id="filter-group" v-model="filters.grupo" @change="load(true)">
              <option value="">
                {{ t('ex.all') }}
              </option><option v-for="g in catalog.grupos" :key="g.id" :value="g.id">
                {{ name(g) }}
              </option>
            </select>
          </div>
          <div class="profile-field">
            <label for="filter-equipment">{{ t('ex.equipamientos') }}</label><select id="filter-equipment" v-model="filters.equipamiento" @change="load(true)">
              <option value="">
                {{ t('ex.all') }}
              </option><option v-for="e in catalog.equipamientos" :key="e.id" :value="e.id">
                {{ name(e) }}
              </option>
            </select>
          </div>
          <div class="profile-field">
            <label for="filter-difficulty">{{ t('ex.difficulty') }}</label><select id="filter-difficulty" v-model="filters.dificultad" @change="load(true)">
              <option value="">
                {{ t('ex.all') }}
              </option><option v-for="level in levels" :key="level" :value="level">
                {{ t(`ex.levels.${level}`) }}
              </option>
            </select>
          </div>
          <div class="profile-field">
            <label for="filter-origin">{{ t('ex.origin') }}</label><select id="filter-origin" v-model="filters.origen" @change="load(true)">
              <option value="TODOS">
                {{ t('ex.all') }}
              </option><option value="SISTEMA">
                {{ t('ex.origins.SISTEMA') }}
              </option><option value="PERSONALIZADO">
                {{ t('ex.origins.PERSONALIZADO') }}
              </option>
            </select>
          </div>
        </div>
      </details>
      <button class="text-button" type="button" @click="clear">
        {{ t('ex.clear') }}
      </button>
      <p v-if="metaError" class="error" role="alert">
        {{ t('ex.metaError') }} <button type="button" class="text-button" @click="loadMetadata">
          {{ t('ex.retry') }}
        </button>
      </p>
    </form>
    <section :aria-label="t('ex.results')" :aria-busy="loading">
      <p v-if="loading" role="status">
        {{ t('ex.loading') }}
      </p>
      <p v-else-if="error" class="error" role="alert">
        {{ t('ex.loadError') }} <button class="text-button" @click="load()">
          {{ t('ex.retry') }}
        </button>
      </p>
      <template v-else>
        <p role="status">
          {{ t('ex.total', { count: result.total }) }}
        </p>
        <p v-if="!result.contenido.length" class="profile-invitation">
          {{ t('ex.empty') }}
        </p>
        <div class="exercise-grid">
          <article v-for="exercise in result.contenido" :key="exercise.id" class="exercise-card">
            <ExerciseVisual :exercise="exercise" />
            <div class="exercise-card-body">
              <small>{{ t(`ex.origins.${exercise.origen}`) }}</small><h2><RouterLink :to="`/app/ejercicios/${exercise.id}`">{{ exercise.nombre }}</RouterLink></h2><p>{{ exercise.principales.map(name).join(', ') }}</p><div class="exercise-tags">
                <span>{{ t(`ex.levels.${exercise.dificultad}`) }}</span><span v-for="e in exercise.equipamientos" :key="e.id">{{ e.codigo === 'OTRO' && exercise.otroEquipamiento ? exercise.otroEquipamiento : name(e) }}</span>
              </div>
            </div>
          </article>
        </div>
        <nav v-if="result.total > 12" class="exercise-pagination" :aria-label="t('ex.pagination')">
          <button class="secondary" :disabled="page === 0" @click="turn(-1)">
            {{ t('ex.previous') }}
          </button><span>{{ t('ex.page', { current: page + 1, total: pages }) }}</span><button class="secondary" :disabled="page + 1 >= pages" @click="turn(1)">
            {{ t('ex.next') }}
          </button>
        </nav>
      </template>
    </section>
  </AppLayout>
</template>
