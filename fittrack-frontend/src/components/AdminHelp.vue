<script setup lang="ts">
import { onUnmounted, ref, watch } from 'vue'
import { useI18n } from 'vue-i18n'
import { ApiError, post } from '../api/client'
import { useAuthStore } from '../stores/auth'
import { useToastStore } from '../stores/toast'

const { t, locale, n } = useI18n()
const auth = useAuthStore(), toast = useToastStore()
const base = '/api/v1/admin/ayuda'
const states = ['PENDIENTE', 'EN_REVISION', 'RESUELTA'] as const
type State = typeof states[number]
interface Ticket { id: number; correo: string; descripcion: string; estado: State; fecha: string }
interface Entry { id: number; administrador: number; fecha: string; anterior: State | null; nuevo: State | null; nota: string | null }
interface Detail { solicitud: Ticket; historial: Entry[] }
interface Inbox { solicitudes: Ticket[]; conteos: { pendientes: number; enRevision: number; resueltas: number }; hayMas: boolean }
const labels = { PENDIENTE: 'pendientes', EN_REVISION: 'enRevision', RESUELTA: 'resueltas' } as const
const inbox = ref<Inbox>(), detail = ref<Detail>()
const search = ref(''), filter = ref<State | ''>(''), page = ref(0), selected = ref<number>()
const loading = ref(false), detailLoading = ref(false), error = ref(false), detailError = ref(false)
const saving = ref(false), note = ref(''), mutationError = ref('')
const nextState = ref<State>(), dialog = ref<HTMLDialogElement>()
let sequence = 0, detailSequence = 0, timer: ReturnType<typeof setTimeout> | undefined
onUnmounted(() => { clearTimeout(timer); sequence++; detailSequence++ })
const date = (value: string) => new Intl.DateTimeFormat(locale.value, { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value))
const stateText = (state: State) => t('adminHelp.' + state)

async function load(next = page.value) {
  clearTimeout(timer)
  const request = ++sequence
  loading.value = true; error.value = false; page.value = next
  try {
    const params = new URLSearchParams({ buscar: search.value.trim(), pagina: String(next) })
    if (filter.value) params.set('estado', filter.value)
    const result = await auth.authorized<Inbox>(base + '?' + params)
    if (request === sequence) inbox.value = result
  } catch { if (request === sequence) error.value = true }
  finally { if (request === sequence) loading.value = false }
}
watch(search, () => {
  sequence++; clearTimeout(timer)
  loading.value = true; error.value = false; page.value = 0
  if (search.value.trim()) timer = setTimeout(() => void load(0), 275)
  else void load(0)
}, { flush: 'sync' })
watch(filter, () => void load(0))
void load()

async function open(id: number) {
  if (selected.value !== id) { detail.value = undefined; note.value = ''; mutationError.value = '' }
  selected.value = id
  const request = ++detailSequence
  detailLoading.value = true; detailError.value = false
  try {
    const result = await auth.authorized<Detail>(base + '/' + id)
    if (request === detailSequence) detail.value = result
  } catch { if (request === detailSequence) detailError.value = true }
  finally { if (request === detailSequence) detailLoading.value = false }
}
function back() { detailSequence++; selected.value = undefined; detail.value = undefined }
function confirm(state: State) { nextState.value = state; mutationError.value = ''; dialog.value?.showModal() }
function dismiss() { if (!saving.value) dialog.value?.close() }
async function save(kind: 'estado' | 'notas') {
  const ticket = detail.value?.solicitud
  const target = nextState.value
  if (!ticket || saving.value || (kind === 'estado' ? !target : !note.value.trim())) return
  saving.value = true; mutationError.value = ''
  try {
    const options = kind === 'estado'
      ? { ...post({ anterior: ticket.estado, nuevo: target }), method: 'PATCH' }
      : post({ nota: note.value.trim() })
    await auth.authorized(base + '/' + ticket.id + '/' + kind, options)
    if (dialog.value?.open) dialog.value.close()
    if (kind === 'notas') note.value = ''
    toast.show(kind === 'notas' ? 'adminHelp.noteSaved' : 'adminHelp.stateSaved')
    await Promise.all([open(ticket.id), load()])
  } catch (cause) {
    if (cause instanceof ApiError && cause.status === 409) {
      if (dialog.value?.open) dialog.value.close()
      mutationError.value = 'adminHelp.conflict'
      await open(ticket.id)
    } else mutationError.value = 'adminHelp.saveError'
  } finally { saving.value = false }
}
</script>

<template>
  <section aria-labelledby="help-inbox-title">
    <h2 id="help-inbox-title">
      {{ t('admin.help') }}
    </h2>
    <div v-if="inbox && !error" class="help-counts">
      <article v-for="state in states" :key="state" class="flow-panel">
        <h3>{{ stateText(state) }}</h3>
        <strong>{{ n(inbox.conteos[labels[state]]) }}</strong>
      </article>
    </div>
    <section v-if="selected === undefined" class="flow-panel">
      <div class="help-toolbar">
        <label for="help-search">{{ t('adminHelp.search') }}</label>
        <input id="help-search" v-model="search" type="search" maxlength="150">
        <label for="help-state">{{ t('adminHelp.state') }}</label>
        <select id="help-state" v-model="filter">
          <option value="">
            {{ t('adminHelp.all') }}
          </option>
          <option v-for="state in states" :key="state" :value="state">
            {{ stateText(state) }}
          </option>
        </select>
      </div>
      <p v-if="loading" role="status">
        {{ t('ex.loading') }}
      </p>
      <template v-else-if="error">
        <p class="error" role="alert">
          {{ t('adminHelp.loadError') }}
        </p>
        <button type="button" class="secondary" @click="load()">
          {{ t('ex.retry') }}
        </button>
      </template>
      <p v-else-if="!inbox?.solicitudes.length">
        {{ t('adminHelp.empty') }}
      </p>
      <ul v-else class="help-list">
        <li v-for="ticket in inbox.solicitudes" :key="ticket.id">
          <div>
            <strong>{{ ticket.correo }}</strong>
            <p>{{ ticket.descripcion }}</p>
            <time :datetime="ticket.fecha">{{ date(ticket.fecha) }}</time>
            <span class="help-state">{{ stateText(ticket.estado) }}</span>
          </div>
          <button type="button" class="secondary" :aria-label="t('adminHelp.openFor', { email: ticket.correo })" @click="open(ticket.id)">
            {{ t('adminHelp.open') }}
          </button>
        </li>
      </ul>
      <div v-if="!loading && !error && (page || inbox?.hayMas)" class="help-toolbar">
        <button type="button" class="secondary" :disabled="!page" @click="load(page - 1)">
          {{ t('final.back') }}
        </button>
        <span>{{ t('admin.page', { page: page + 1 }) }}</span>
        <button type="button" class="secondary" :disabled="!inbox?.hayMas" @click="load(page + 1)">
          {{ t('admin.next') }}
        </button>
      </div>
    </section>
    <section v-else class="flow-panel">
      <button type="button" class="secondary" :disabled="saving" @click="back">
        {{ t('adminHelp.back') }}
      </button>
      <p v-if="detailLoading" role="status">
        {{ t('ex.loading') }}
      </p>
      <template v-else-if="detailError">
        <p class="error" role="alert">
          {{ t('adminHelp.loadError') }}
        </p>
        <button type="button" class="secondary" @click="open(selected)">
          {{ t('ex.retry') }}
        </button>
      </template>
      <template v-else-if="detail">
        <h3>{{ detail.solicitud.correo }}</h3>
        <time :datetime="detail.solicitud.fecha">{{ date(detail.solicitud.fecha) }}</time>
        <span class="help-state">{{ stateText(detail.solicitud.estado) }}</span>
        <h4>{{ t('adminHelp.message') }}</h4>
        <p class="help-message">
          {{ detail.solicitud.descripcion }}
        </p>
        <div class="help-toolbar">
          <button v-for="state in states.filter(item => item !== detail?.solicitud.estado)" :key="state" type="button" class="secondary" aria-haspopup="dialog" :disabled="saving" @click="confirm(state)">
            {{ t('adminHelp.mark', { state: stateText(state) }) }}
          </button>
        </div>
        <form @submit.prevent="save('notas')">
          <label for="help-internal-note">{{ t('adminHelp.note') }}</label>
          <textarea id="help-internal-note" v-model="note" rows="3" maxlength="2000" required :disabled="saving" />
          <button type="submit" class="primary" :aria-busy="saving" :disabled="saving || !note.trim()">
            {{ t(saving ? 'ex.saving' : 'adminHelp.saveNote') }}
          </button>
        </form>
        <p v-if="mutationError" class="error" role="alert">
          {{ t(mutationError) }}
        </p>
        <h4>{{ t('adminHelp.history') }}</h4>
        <p v-if="!detail.historial.length">
          {{ t('adminHelp.noHistory') }}
        </p>
        <ul v-else class="help-list">
          <li v-for="entry in detail.historial" :key="entry.id">
            <div>
              <time :datetime="entry.fecha">{{ date(entry.fecha) }}</time>
              <span> · {{ t('adminHelp.actor', { id: entry.administrador }) }}</span>
              <p v-if="entry.nota" class="help-message">
                {{ entry.nota }}
              </p>
              <p v-else-if="entry.anterior && entry.nuevo">
                {{ t('adminHelp.changed', { from: stateText(entry.anterior), to: stateText(entry.nuevo) }) }}
              </p>
            </div>
          </li>
        </ul>
      </template>
    </section>
    <dialog ref="dialog" class="finish-dialog" aria-labelledby="confirm-help-state" @cancel.prevent="dismiss">
      <h3 id="confirm-help-state">
        {{ t('adminHelp.confirm') }}
      </h3>
      <p v-if="nextState">
        {{ t('adminHelp.mark', { state: stateText(nextState) }) }}
      </p>
      <p v-if="mutationError" class="error" role="alert">
        {{ t(mutationError) }}
      </p>
      <div class="finish-actions">
        <button type="button" class="secondary" autofocus :disabled="saving" @click="dismiss">
          {{ t('ex.cancel') }}
        </button>
        <button type="button" class="primary" :aria-busy="saving" :disabled="saving" @click="save('estado')">
          {{ t(saving ? 'ex.saving' : 'flow.confirm') }}
        </button>
      </div>
    </dialog>
  </section>
</template>

<style scoped>
.help-counts { display:grid; grid-template-columns:repeat(auto-fit,minmax(min(100%, 11rem),1fr)); gap:.75rem; }
.help-counts strong { font-size:1.75rem; color:var(--accent); }
.help-toolbar { display:flex; align-items:center; flex-wrap:wrap; gap:.75rem; margin-block:1rem; }
.help-toolbar input,.help-toolbar select { width:auto; max-width:100%; }
.help-list { list-style:none; padding:0; }
.help-list li { display:flex; flex-wrap:wrap; justify-content:space-between; align-items:center; gap:1rem; border-top:1px solid var(--line); padding:.85rem 0; }
.help-list p { margin:.3rem 0; }
.help-state { display:inline-block; margin-inline-start:.5rem; padding:.15rem .55rem; border-radius:.5rem; background:var(--soft); color:var(--accent); }
section { overflow-wrap:anywhere; }
.help-message { white-space:pre-wrap; }
textarea { display:block; width:100%; margin:.4rem 0 .75rem; padding:.65rem; resize:vertical; color:var(--text); background:var(--surface); border:1px solid var(--line); border-radius:.5rem; font:inherit; }
</style>
