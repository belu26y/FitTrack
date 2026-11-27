<script setup lang="ts">
import { computed, ref, watch, onUnmounted } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute } from 'vue-router'
import AppLayout from '../layouts/AppLayout.vue'
import AppFooter from '../components/common/AppFooter.vue'
import AdminDashboard from '../components/AdminDashboard.vue'
import AdminHelp from '../components/AdminHelp.vue'
import AdminSystemStatus from '../components/AdminSystemStatus.vue'
import ExerciseForm from '../components/ExerciseForm.vue'
import { adminCatalog, getCatalogExercise, metadata, setCatalogAvailability, type CatalogExercise, type Exercise, type Metadata } from '../api/exercises'
import { ApiError, post } from '../api/client'
import { useAuthStore } from '../stores/auth'
import { useToastStore } from '../stores/toast'

interface Account {
  id: number
  nombre: string | null
  correo: string
  rol: string
  estado: 'ACTIVO' | 'INACTIVO' | 'BLOQUEADO'
  correoVerificado: boolean
  fechaRegistro: string
}
const { t, te, locale } = useI18n()
const route = useRoute()
const auth = useAuthStore()
const toast = useToastStore()
const base = '/api/v1/admin/usuarios'
const managing = computed(() => route.query.seccion === 'administradores')
const canManage = ref(false)
const password = ref('')
interface RoleChange { actor: string; cuenta: string; rolAnterior: string; rolNuevo: string; fecha: string }
const history = ref<RoleChange[]>([]), historyPage = ref(0), historyError = ref(false)
let historyRequest = 0
const search = ref(''), page = ref(0), more = ref(false), accounts = ref<Account[]>([])
const userTotal = ref(0), userSearchInput = ref<HTMLInputElement>()
const loading = ref(false), saving = ref(false), error = ref(''), actionError = ref('')
const target = ref<Account>(), dialog = ref<HTMLDialogElement>()
let request = 0
let searchTimer: ReturnType<typeof setTimeout> | undefined
let requestedPage = 0
const catalog = ref<CatalogExercise[]>(), catalogMetadata = ref<Metadata>(), catalogLoading = ref(false), catalogError = ref(false)
const catalogSearch = ref('')
const catalogArchived = ref(false), editingExercise = ref<Exercise>()
const exerciseDialog = ref<HTMLDialogElement>(), pendingExercise = ref<CatalogExercise>()
const catalogSaving = ref(false), catalogActionError = ref(false)
const expandedGroups = ref(new Set<number>())
const normalizeName = (name: string) => name.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()
const catalogFilter = computed(() => normalizeName(catalogSearch.value.trim()))
const matchingExercises = computed(() => (catalog.value ?? []).filter(exercise =>
  !catalogFilter.value || normalizeName(exercise.nombre).includes(catalogFilter.value)
  || normalizeName(exercise.nombreAlternativo ?? '').includes(catalogFilter.value),
))
let catalogRequest = 0
const catalogGroups = computed(() => {
  const sorter = new Intl.Collator(locale.value)
  const groups = new Map<number, { id: number; name: string; exercises: CatalogExercise[] }>()
  for (const exercise of matchingExercises.value) {
    const muscles = exercise.principales.filter(muscle => muscle.id > 0 && muscle.nombre.trim())
    for (const muscle of muscles.length ? muscles : [{ id: 0, nombre: t('admin.catalogUngrouped'), codigo: null }]) {
      const key = `ex.options.${muscle.codigo}`
      const group = groups.get(muscle.id) ?? {
        id: muscle.id, name: muscle.codigo && te(key) ? t(key) : muscle.nombre, exercises: [],
      }
      if (!group.exercises.some(item => item.id === exercise.id)) group.exercises.push(exercise)
      groups.set(muscle.id, group)
    }
  }
  for (const group of groups.values()) group.exercises.sort((a, b) => sorter.compare(a.nombre, b.nombre))
  return [...groups.values()].sort((a, b) => Number(!a.id) - Number(!b.id) || sorter.compare(a.name, b.name))
})
async function loadCatalog(form?: 'create' | number) {
  const sequence = ++catalogRequest
  catalogLoading.value = true; catalogError.value = false
  try {
    if (form !== undefined) {
      const [data, exercise] = await Promise.all([metadata(), typeof form === 'number' ? getCatalogExercise(form) : undefined])
      if (sequence === catalogRequest) { catalogMetadata.value = data; editingExercise.value = exercise }
    } else {
      const data = await adminCatalog(catalogArchived.value)
      if (sequence === catalogRequest) catalog.value = data
    }
  } catch { if (sequence === catalogRequest) catalogError.value = true }
  finally { if (sequence === catalogRequest) catalogLoading.value = false }
}
function selectCatalog(archived: boolean) {
  if (catalogArchived.value === archived) return
  catalogArchived.value = archived
  catalog.value = undefined
  void loadCatalog()
}
function confirmCatalogState(exercise: CatalogExercise) {
  pendingExercise.value = exercise; catalogActionError.value = false
  exerciseDialog.value?.showModal()
}
function dismissCatalogState() {
  if (!catalogSaving.value) exerciseDialog.value?.close()
}
async function changeCatalogState() {
  const exercise = pendingExercise.value
  if (!exercise || catalogSaving.value) return
  const restore = catalogArchived.value
  catalogSaving.value = true; catalogActionError.value = false
  try {
    await setCatalogAvailability(exercise.id, restore)
    catalog.value = catalog.value?.filter(item => item.id !== exercise.id)
    exerciseDialog.value?.close()
    toast.show(restore ? 'admin.catalogRestored' : 'admin.catalogArchived')
    await loadCatalog()
  } catch { catalogActionError.value = true }
  finally { catalogSaving.value = false }
}
const catalogInput = ref<HTMLInputElement>()
function clearCatalogSearch() {
  catalogSearch.value = ''
  catalogInput.value?.focus()
}
function rememberGroup(id: number, event: Event) {
  if (catalogFilter.value || !(event.currentTarget instanceof HTMLDetailsElement)) return
  if (event.currentTarget.open) expandedGroups.value.add(id)
  else expandedGroups.value.delete(id)
}
function catalogSaved() {
  catalogMetadata.value = undefined
  toast.show(editingExercise.value ? 'admin.catalogEdited' : 'admin.exerciseSaved')
  editingExercise.value = undefined
  catalogArchived.value = false
  void loadCatalog()
}
onUnmounted(() => { request++; catalogRequest++; clearTimeout(searchTimer) })
void auth.authorized<{ gestionarAdministradores: boolean }>(base + '/permisos')
  .then(data => { canManage.value = data.gestionarAdministradores }).catch(() => {})
async function loadHistory(next = 0) {
  const sequence = ++historyRequest
  historyError.value = false
  try {
    const data = await auth.authorized<RoleChange[]>(base + '/historial-roles?pagina=' + next)
    if (sequence === historyRequest) { history.value = data; historyPage.value = next }
  } catch { if (sequence === historyRequest) historyError.value = true }
}
async function load(next = 0) {
  clearTimeout(searchTimer)
  requestedPage = next
  const sequence = ++request
  loading.value = true; error.value = ''
  try {
    const params = new URLSearchParams({ buscar: search.value.trim(), pagina: String(next) })
    if (managing.value) params.set('gestionar', 'true')
    const data = await auth.authorized<{ usuarios: Account[]; hayMas: boolean; total: number }>(base + '?' + params)
    if (sequence === request) {
      accounts.value = data.usuarios; more.value = data.hayMas; page.value = next; userTotal.value = data.total
    }
  } catch { if (sequence === request) error.value = 'admin.loadError' }
  finally { if (sequence === request) loading.value = false }
}
watch(() => route.query.seccion, section => {
  if (section === 'usuarios' || section === 'administradores') void load()
  else { request++; clearTimeout(searchTimer) }
  if (section === 'administradores') void loadHistory()
  else historyRequest++
}, { immediate: true })
watch(search, value => {
  if (route.query.seccion !== 'usuarios' && !managing.value) return
  request++
  clearTimeout(searchTimer)
  loading.value = true; error.value = ''
  if (!value.trim()) void load()
  else searchTimer = setTimeout(() => void load(), 275)
}, { flush: 'sync' })
watch([() => route.query.seccion, locale], ([section]) => {
  if (section === 'catalogo') void loadCatalog()
  else { catalogRequest++; catalogLoading.value = false; catalogMetadata.value = undefined }
}, { immediate: true })
function clearUserSearch() {
  search.value = ''
  userSearchInput.value?.focus()
}
function open(account: Account) {
  target.value = account; actionError.value = ''; password.value = ''; dialog.value?.showModal()
}
function dismiss() { if (!saving.value) { password.value = ''; dialog.value?.close() } }
async function change() {
  const account = target.value
  if (!account || saving.value) return
  saving.value = true; actionError.value = ''
  try {
    if (managing.value) {
      await auth.authorized(base + '/' + account.id + '/rol', {
        ...post({ administrador: account.rol !== 'ADMINISTRADOR', contrasena: password.value }), method: 'PATCH',
      })
      dialog.value?.close()
      toast.show('admin.roleSaved')
      await Promise.all([load(), loadHistory()])
      return
    }
    await auth.authorized(base + '/' + account.id + '/estado', { ...post({ suspender: account.estado === 'ACTIVO' }), method: 'PATCH' })
    dialog.value?.close()
    toast.show(account.estado === 'ACTIVO' ? 'admin.suspended' : 'admin.reactivated')
    const estado = account.estado === 'ACTIVO' ? 'INACTIVO' : 'ACTIVO'
    accounts.value = accounts.value.map(item => item.id === account.id ? { ...item, estado } : item)
  } catch (cause) {
    actionError.value = cause instanceof ApiError && cause.status === 409 ? 'admin.conflict'
      : managing.value && cause instanceof ApiError && cause.status === 403 ? 'admin.roleDenied' : 'admin.changeError'
  } finally { saving.value = false; password.value = '' }
}
</script>

<template>
  <AppLayout>
    <h1>{{ t('admin.title') }}</h1>
    <nav class="admin-nav" :aria-label="t('admin.title')">
      <RouterLink class="secondary" to="/admin" :aria-current="!route.query.seccion ? 'page' : undefined">{{ t('admin.dashboard') }}</RouterLink>
      <RouterLink class="secondary" to="/admin?seccion=usuarios" :aria-current="route.query.seccion === 'usuarios' ? 'page' : undefined">{{ t('admin.users') }}</RouterLink>
      <RouterLink v-if="canManage" class="secondary" to="/admin?seccion=administradores" :aria-current="managing ? 'page' : undefined">{{ t('admin.manageRoles') }}</RouterLink>
      <RouterLink class="secondary" to="/admin?seccion=catalogo" :aria-current="route.query.seccion === 'catalogo' ? 'page' : undefined">{{ t('admin.catalog') }}</RouterLink>
      <RouterLink class="secondary" to="/admin?seccion=ayuda" :aria-current="route.query.seccion === 'ayuda' ? 'page' : undefined">{{ t('admin.help') }}</RouterLink>
      <RouterLink class="secondary" to="/admin?seccion=sistema" :aria-current="route.query.seccion === 'sistema' ? 'page' : undefined">{{ t('admin.system') }}</RouterLink>
    </nav>
    <section v-if="route.query.seccion === 'usuarios' || managing" class="flow-panel">
      <h2>{{ t(managing ? 'admin.manageRoles' : 'admin.users') }}</h2>
      <p v-if="managing">
        {{ t('admin.roleSearch') }}
      </p>
      <div class="admin-nav" role="search" :aria-label="t('admin.search')">
        <label for="admin-search">{{ t('admin.search') }}</label>
        <input id="admin-search" ref="userSearchInput" v-model="search" maxlength="150" type="search">
        <button v-if="search" type="button" class="secondary admin-user-clear" @click="clearUserSearch">
          {{ t('admin.clearUsers') }}
        </button>
      </div>
      <p v-if="error" role="alert" class="error">
        {{ t(error) }}
      </p>
      <button v-if="error" type="button" class="secondary" @click="load(requestedPage)">
        {{ t('ex.retry') }}
      </button>
      <p v-else-if="loading" role="status">
        {{ t('ex.loading') }}
      </p>
      <p v-else-if="!accounts.length">
        {{ t(search.trim() ? 'admin.noUserMatches' : 'admin.empty') }}
      </p>
      <div v-else class="admin-results">
        <article v-for="account in accounts" :key="account.id" class="flow-panel">
          <h3>{{ account.nombre || account.correo }}</h3>
          <p v-if="account.nombre">
            {{ account.correo }}
          </p>
          <p>{{ t('admin.registered', { date: new Date(account.fechaRegistro).toLocaleDateString(locale) }) }}</p>
          <p>{{ t(account.correoVerificado ? 'admin.verified' : 'admin.unverified') }} · {{ t('admin.' + account.estado) }}</p>
          <p>{{ t(account.rol === 'ADMINISTRADOR' ? 'admin.administrator' : 'admin.member') }}</p>
          <button
            v-if="account.id !== auth.user?.idUsuario && (managing ? canManage : account.estado !== 'BLOQUEADO')"
            type="button" class="secondary" aria-haspopup="dialog" @click="open(account)"
          >
            {{ t(managing ? (account.rol === 'ADMINISTRADOR' ? 'admin.revokeRole' : 'admin.grantRole') :
              (account.estado === 'ACTIVO' ? 'admin.suspend' : 'admin.reactivate')) }}
          </button>
        </article>
      </div>
      <section v-if="managing && canManage" class="flow-panel">
        <h3>{{ t('admin.roleHistory') }}</h3>
        <p v-if="historyError" role="alert">
          {{ t('admin.loadError') }}
        </p>
        <button v-if="historyError" type="button" class="secondary" @click="loadHistory(historyPage)">
          {{ t('ex.retry') }}
        </button>
        <p v-else-if="!history.length">
          {{ t('admin.roleHistoryEmpty') }}
        </p>
        <ul v-else>
          <li v-for="(entry, index) in history.slice(0, 20)" :key="index">
            {{ t(entry.rolNuevo === 'ADMINISTRADOR' ? 'admin.roleGrantedBy' : 'admin.roleRevokedBy',
                 { actor: entry.actor, account: entry.cuenta, date: new Date(entry.fecha).toLocaleString(locale) }) }}
          </li>
        </ul>
        <div v-if="historyPage || history.length > 20" class="admin-nav">
          <button class="secondary" :disabled="!historyPage" @click="loadHistory(historyPage - 1)">
            {{ t('final.back') }}
          </button>
          <button class="secondary" :disabled="history.length <= 20" @click="loadHistory(historyPage + 1)">
            {{ t('admin.next') }}
          </button>
        </div>
      </section>
      <p v-if="!loading && !error && userTotal" role="status">
        {{ t('admin.userCount', userTotal) }}
      </p>
      <div v-if="!loading && !error && (page || more)" class="admin-nav">
        <button class="secondary" :disabled="loading || !page" @click="load(page - 1)">
          {{ t('final.back') }}
        </button>
        <span>{{ t('admin.page', { page: page + 1 }) }}</span>
        <button class="secondary" :disabled="loading || !more" @click="load(page + 1)">
          {{ t('admin.next') }}
        </button>
      </div>
    </section>
    <section v-else-if="route.query.seccion === 'catalogo'" class="flow-panel">
      <h2>{{ t('admin.catalog') }}</h2>
      <p>{{ t('admin.catalogIntro') }}</p>
      <p v-if="catalogError" class="error" role="alert">
        {{ t('ex.loadError') }}
      </p>
      <button v-if="catalogError" type="button" class="secondary" @click="loadCatalog()">
        {{ t('ex.retry') }}
      </button>
      <p v-if="catalogLoading" role="status">
        {{ t('ex.loading') }}
      </p>
      <ExerciseForm v-if="catalogMetadata" :catalog="catalogMetadata" :exercise="editingExercise" global-catalog @cancel="catalogMetadata = undefined" @saved="catalogSaved" />
      <template v-else>
        <div class="catalog-tools">
          <button class="primary" :disabled="catalogLoading" @click="loadCatalog('create')">
            {{ t('ex.create') }}
          </button>
          <div class="catalog-search" role="search" :aria-label="t('admin.catalogSearch')">
            <label for="catalog-search">{{ t('admin.catalogSearch') }}</label>
            <input id="catalog-search" ref="catalogInput" v-model="catalogSearch" maxlength="150" type="search">
            <button v-if="catalogSearch" class="secondary catalog-clear" type="button" @click="clearCatalogSearch">
              {{ t('admin.catalogClear') }}
            </button>
          </div>
        </div>
        <div class="admin-nav segmented" :aria-label="t('admin.catalog')">
          <button type="button" :aria-pressed="!catalogArchived" @click="selectCatalog(false)">
            {{ t('admin.catalogActive') }}
          </button>
          <button type="button" :aria-pressed="catalogArchived" @click="selectCatalog(true)">
            {{ t('admin.catalogArchivedList') }}
          </button>
        </div>
        <div v-if="catalogGroups.length" class="catalog-groups" :aria-busy="catalogLoading">
          <details v-for="group in catalogGroups" :key="`${Boolean(catalogFilter)}-${group.id}`" class="catalog-group" :open="!!catalogFilter || expandedGroups.has(group.id)" @toggle="rememberGroup(group.id, $event)">
            <summary><span>{{ group.name }}</span><small>{{ t('flow.startExerciseCount', group.exercises.length) }}</small></summary>
            <ul class="catalog-exercises">
              <li v-for="exercise in group.exercises" :key="exercise.id">
                <span>{{ exercise.nombre }}</span>
                <div class="catalog-actions">
                  <button v-if="!catalogArchived" type="button" class="secondary" :disabled="catalogLoading" @click="loadCatalog(exercise.id)">
                    {{ t('admin.catalogEdit') }}
                  </button>
                  <button type="button" class="secondary" aria-haspopup="dialog" :disabled="catalogSaving" @click="confirmCatalogState(exercise)">
                    {{ t(catalogArchived ? 'admin.catalogRestore' : 'admin.catalogArchive') }}
                  </button>
                </div>
              </li>
            </ul>
          </details>
        </div>
        <p v-else-if="catalog && !catalogLoading && !catalogError" role="status">
          {{ t(catalogFilter ? 'admin.catalogNoMatch' : 'admin.catalogEmpty') }}
        </p>
      </template>
      <dialog ref="exerciseDialog" class="finish-dialog" aria-labelledby="catalog-confirm" @cancel.prevent="dismissCatalogState">
        <h3 id="catalog-confirm">
          {{ t(catalogArchived ? 'admin.catalogConfirmRestore' : 'admin.catalogConfirmArchive') }}
        </h3>
        <p>{{ pendingExercise?.nombre }}</p>
        <p>{{ t(catalogArchived ? 'admin.catalogRestoreInfo' : 'admin.catalogArchiveInfo') }}</p>
        <p v-if="catalogActionError" class="error" role="alert">
          {{ t('admin.catalogActionError') }}
        </p>
        <div class="finish-actions">
          <button type="button" class="secondary" autofocus :disabled="catalogSaving" @click="dismissCatalogState">
            {{ t('ex.cancel') }}
          </button>
          <button type="button" class="primary" :aria-busy="catalogSaving" :disabled="catalogSaving" @click="changeCatalogState">
            {{ t(catalogSaving ? 'ex.saving' : 'flow.confirm') }}
          </button>
        </div>
      </dialog>
    </section>
    <AdminHelp v-else-if="route.query.seccion === 'ayuda'" />
    <AdminSystemStatus v-else-if="route.query.seccion === 'sistema'" />
    <AdminDashboard v-else />
    <dialog ref="dialog" class="finish-dialog" aria-labelledby="admin-confirm" @cancel.prevent="dismiss">
      <h2 id="admin-confirm">
        {{ t(managing ? (target?.rol === 'ADMINISTRADOR' ? 'admin.revokeRole' : 'admin.grantRole') :
          (target?.estado === 'ACTIVO' ? 'admin.confirmSuspend' : 'admin.confirmReactivate')) }}
      </h2>
      <p>{{ target?.correo }}</p>
      <label v-if="managing" for="admin-confirm-password">{{ t('admin.rolePassword') }}</label>
      <input
        v-if="managing" id="admin-confirm-password" v-model="password" type="password"
        autocomplete="current-password" maxlength="256" :disabled="saving"
      >
      <p v-if="actionError" class="error" role="alert">
        {{ t(actionError) }}
      </p>
      <div class="finish-actions">
        <button type="button" class="secondary" autofocus :disabled="saving" @click="dismiss">
          {{ t('ex.cancel') }}
        </button>
        <button type="button" class="primary" :aria-busy="saving" :disabled="saving || (managing && !password)" @click="change">
          {{ t(saving ? 'ex.saving' : 'flow.confirm') }}
        </button>
      </div>
    </dialog>
    <AppFooter />
  </AppLayout>
</template>

<style scoped>
.admin-nav { display: flex; align-items: center; flex-wrap: wrap; gap: .75rem; margin-bottom: 1rem; }
.admin-nav input { width: min(100%, 22rem); }
.admin-user-clear { min-height:36px; padding:.35rem .7rem; }
.admin-nav [aria-current="page"] { border-color: var(--border-accent); }
.admin-results { display: grid; grid-template-columns: repeat(auto-fit, minmax(min(100%, 17rem), 1fr)); gap: .75rem; overflow-wrap: anywhere; }
.finish-dialog { overflow-wrap: anywhere; }
.catalog-tools, .catalog-search { display:flex; flex-wrap:wrap; align-items:center; gap:.75rem; }
.catalog-tools { justify-content:space-between; margin-bottom:1rem; }
.catalog-search input { width:min(100%, 18rem); min-width:0; }
.catalog-clear { min-height:36px; padding:.35rem .7rem; }
.catalog-groups { display:grid; gap:.75rem; margin-bottom:1rem; }
.catalog-group { border:1px solid var(--line); border-radius:12px; background:var(--soft); overflow-wrap:anywhere; }
.catalog-group summary { cursor:pointer; padding:.75rem 1rem; font-weight:700; }
.catalog-group summary small { margin-inline-start:.75rem; color:var(--muted); font-weight:400; }
.catalog-exercises { list-style:none; margin:0; padding:0 1rem .75rem; }
.catalog-exercises li,.catalog-actions { display:flex; flex-wrap:wrap; align-items:center; gap:.5rem; }
.catalog-exercises li { justify-content:space-between; border-top:1px solid var(--line); padding:.55rem 0; }
</style>
