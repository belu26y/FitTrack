<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { useAuthStore } from '../stores/auth'

interface Event {
  id: string
  fecha: string
  usuario: number | null
  categoria: string
  accion: string
  resultado: string
}

const { t, locale } = useI18n()
const auth = useAuthStore()
const categories = ['AUTENTICACION', 'SEGURIDAD', 'ADMINISTRACION', 'CATALOGO', 'IA', 'SOPORTE']
const results = ['CORRECTO', 'FALLIDO', 'SOLICITADO']
const filters = ref({ usuario: '', categoria: '', resultado: '', desde: '', hasta: '' })
const events = ref<Event[]>([])
const page = ref(0)
const more = ref(false)
const loading = ref(false)
const failed = ref(false)
let applied = new URLSearchParams()
function apply() {
  applied = new URLSearchParams(Object.entries(filters.value).filter(([, value]) => value.trim()))
  return load(0)
}
async function load(next: number) {
  loading.value = true
  failed.value = false
  try {
    const params = new URLSearchParams(applied)
    params.set('pagina', String(next))
    const response = await auth.authorized<{ eventos: Event[]; hayMas: boolean }>(
      '/api/v1/admin/actividad?' + params,
    )
    events.value = response.eventos
    more.value = response.hayMas
    page.value = next
  } catch { failed.value = true }
  finally { loading.value = false }
}
function date(value: string) {
  return new Intl.DateTimeFormat(locale.value, {
    timeZone: 'America/La_Paz', dateStyle: 'short', timeStyle: 'short',
  }).format(new Date(value))
}
onMounted(apply)
</script>

<template>
  <section class="flow-panel" aria-labelledby="activity-title">
    <h2 id="activity-title">{{ t('activity.title') }}</h2>
    <form @submit.prevent="apply">
      <fieldset class="filters" :disabled="loading">
        <label>{{ t('activity.userSearch') }}<input v-model="filters.usuario" maxlength="100" /></label>
        <label>{{ t('activity.category') }}<select v-model="filters.categoria">
          <option value="">{{ t('activity.all') }}</option>
          <option v-for="category in categories" :key="category" :value="category">{{ t('activity.' + category) }}</option>
        </select></label>
        <label>{{ t('activity.result') }}<select v-model="filters.resultado">
          <option value="">{{ t('activity.all') }}</option>
          <option v-for="result in results" :key="result" :value="result">{{ t('activity.' + result) }}</option>
        </select></label>
        <label>{{ t('activity.from') }}<input v-model="filters.desde" type="date" :max="filters.hasta || undefined" /></label>
        <label>{{ t('activity.to') }}<input v-model="filters.hasta" type="date" :min="filters.desde || undefined" /></label>
        <button class="secondary">{{ t('activity.apply') }}</button>
      </fieldset>
    </form>
    <p v-if="loading" role="status">{{ t('activity.loading') }}</p>
    <p v-else-if="failed" role="alert">{{ t('activity.error') }}</p>
    <p v-else-if="!events.length" role="status">{{ t('activity.empty') }}</p>
    <div v-else class="event-table">
      <table>
        <thead><tr>
          <th scope="col">{{ t('activity.date') }}</th>
          <th scope="col">{{ t('activity.user') }}</th>
          <th scope="col">{{ t('activity.category') }}</th>
          <th scope="col">{{ t('activity.action') }}</th>
          <th scope="col">{{ t('activity.result') }}</th>
        </tr></thead>
        <tbody>
          <tr v-for="event in events" :key="event.id">
            <td><time :datetime="event.fecha">{{ date(event.fecha) }}</time></td>
            <td>{{ event.usuario == null ? t('activity.unknown') : '#' + event.usuario }}</td>
            <td>{{ t('activity.' + event.categoria) }}</td>
            <td>{{ t('activity.' + event.accion) }}</td>
            <td><span class="result" :class="event.resultado">{{ t('activity.' + event.resultado) }}</span></td>
          </tr>
        </tbody>
      </table>
    </div>
    <div v-if="page || more" class="pagination">
      <button class="secondary" :disabled="loading || page === 0" @click="load(page - 1)">{{ t('activity.previous') }}</button>
      <span>{{ page + 1 }}</span>
      <button class="secondary" :disabled="loading || !more" @click="load(page + 1)">{{ t('activity.next') }}</button>
    </div>
  </section>
</template>

<style scoped>
.filters { display: flex; align-items: end; flex-wrap: wrap; gap: .75rem; border: 0; padding: 0; margin: 0 0 1rem; }
.filters label { display: grid; gap: .25rem; }
.filters :is(input, select) { max-width: 100%; }
.event-table { overflow-x: auto; }
table { width: 100%; border-collapse: collapse; }
th, td { padding: .65rem; text-align: start; border-bottom: 1px solid currentColor; }
.result { display: inline-block; border-radius: .4rem; padding: .15rem .4rem; }
.CORRECTO { background: #dcfce7; color: #14532d; }
.FALLIDO { background: #fee2e2; color: #7f1d1d; }
.pagination { display: flex; align-items: center; gap: .75rem; margin-top: 1rem; }
</style>
