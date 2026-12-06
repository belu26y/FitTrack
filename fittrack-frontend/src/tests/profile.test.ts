import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { useAuthStore } from '../stores/auth'
import { useProfileStore } from '../stores/profile'
import { useToastStore } from '../stores/toast'
import { sessionGuard } from '../router'
import { i18n } from '../i18n'
import ProfileView from '../views/ProfileView.vue'
import PreferencesView from '../views/PreferencesView.vue'
import GoogleSignIn from '../components/auth/GoogleSignIn.vue'
import DashboardView from '../views/DashboardView.vue'
import { profileErrors } from '../api/profile'
import type { Profile, ProfileInput } from '../types/profile'

const user = { idUsuario: 1, correo: 'test@example.test', rol: 'USUARIO' }
const empty: Profile = { identidad: user, nombre: null, apellidos: null, nombreUsuario: null, fechaNacimiento: null, edad: null, estaturaCm: null, pesoKg: null, nivelExperiencia: null, disponibilidadSemanal: null, objetivos: [], genero: null, perfilCompleto: false }
const input: ProfileInput = { nombre: 'Ana', apellidos: 'Pérez', nombreUsuario: 'ana_fit', fechaNacimiento: '1995-06-15', estaturaCm: 165.5, pesoKg: 62.5, nivelExperiencia: 'PRINCIPIANTE', disponibilidadSemanal: 3, idsObjetivos: [1], genero: 'MUJER' }
const complete: Profile = { ...empty, ...input, objetivos: [{ idObjetivo: 1, nombre: 'GANAR_MASA_MUSCULAR' }], perfilCompleto: true }
const reply = (body: unknown, status = 200) => new Response(status === 204 ? null : JSON.stringify(body), { status })
let wrapper: VueWrapper | undefined
beforeEach(() => { setActivePinia(createPinia()); i18n.global.locale.value = 'es' })
afterEach(() => { wrapper?.unmount(); useToastStore().clear(); vi.useRealTimers() })
function network(initial = empty) {
  let current = initial
  return vi.fn(async (url: string, init?: RequestInit) => {
    if (url.endsWith('/no-leidas')) return reply({ noLeidas: 0 })
    if (url.includes('/entrenamiento-hoy')) return reply({ estado: 'SIN_PLAN', fecha: '2026-11-10', dia: 'MARTES' })
    if (url.endsWith('/perfil/foto')) return reply(null, 204)
    if (url.endsWith('/api/v1/objetivos')) return reply([{ idObjetivo: 1, nombre: 'GANAR_MASA_MUSCULAR' }, { idObjetivo: 2, nombre: 'AUMENTAR_FUERZA' }])
    if (url.endsWith('/api/v1/perfil') && !init?.method) return reply(current)
    if (url.endsWith('/api/v1/perfil/web') && init?.method === 'PUT') {
      current = { ...complete, ...JSON.parse(init.body as string) }
      return reply(current)
    }
    if (url.endsWith('/logout')) return reply(null, 204)
    throw new Error(`Unexpected request: ${url}`)
  })
}
async function page(path: string, fetch = network(), authenticated = true) {
  vi.stubGlobal('fetch', fetch)
  const auth = useAuthStore()
  if (authenticated) { auth.user = user; auth.accessToken = 'test-access' }
  const router = createRouter({ history: createMemoryHistory(), routes: [
    { path: '/app', component: DashboardView, meta: { requiresAuth: true } },
    { path: '/app/preferencias', component: PreferencesView, meta: { requiresAuth: true } },
    { path: '/app/perfil', component: ProfileView, meta: { requiresAuth: true } },
    { path: '/app/:pathMatch(.*)*', component: { template: '<p>Module</p>' }, meta: { requiresAuth: true } },
    { path: '/login', name: 'login', component: { template: '<p>Login</p>' } },
  ] })
  router.beforeEach(sessionGuard(auth))
  await router.push(path); await router.isReady()
  wrapper = mount({ template: '<RouterView />' }, { global: { plugins: [router, i18n] } })
  await flushPromises()
  return { router, auth, fetch, store: useProfileStore(), view: wrapper }
}
async function fill(view: VueWrapper) {
  for (const field of ['nombre', 'apellidos', 'nombreUsuario', 'fechaNacimiento', 'estaturaCm', 'pesoKg', 'nivelExperiencia', 'disponibilidadSemanal'] as const)
    await view.get(`#profile-${field}`).setValue(String(input[field]))
  await view.get('.goal-choice input').setValue(true)
  await view.get('#profile-genero').setValue(input.genero!)
}

it('loads own profile, active goals and read-only identity using Bearer', async () => {
  const { view, fetch } = await page('/app/perfil')
  expect(fetch).toHaveBeenCalledTimes(4)
  expect(new Headers(fetch.mock.calls[0]![1]?.headers).get('Authorization')).toBe('Bearer test-access')
  expect(view.get('#profile-email').attributes('readonly')).toBeDefined()
  expect((view.get('#profile-email').element as HTMLInputElement).value).toBe(user.correo)
  expect(view.findAll('fieldset')).toHaveLength(3)
  expect(view.get('#profile-idsObjetivos').text()).toContain('Ganar masa muscular')
})
it('shows incomplete onboarding without blocking overview and allows completing later', async () => {
  const { view, router, store } = await page('/app')
  expect(router.currentRoute.value.path).toBe('/app')
  expect(view.text()).toContain('Completa tu perfil')
  const later = view.findAll('button').find(button => button.text() === 'Completar después')!
  await later.trigger('click')
  expect(store.deferred).toBe(true)
  expect(view.find('.profile-invitation').exists()).toBe(false)
  expect(view.find('.today-panel').exists()).toBe(true)
  expect(view.get('.today-panel a[href="/app/perfil"]').text()).toBe('Completar perfil')
})
it('complete later from profile navigates to overview without a redirect loop', async () => {
  const { view, router } = await page('/app/perfil')
  await view.findAll('button').find(button => button.text() === 'Completar después')!.trigger('click')
  await flushPromises()
  expect(router.currentRoute.value.path).toBe('/app')
  expect(view.find('.today-panel').exists()).toBe(true)
  expect(view.find('.profile-invitation').exists()).toBe(false)
})
it('validates required inputs accessibly before submitting', async () => {
  const { view, fetch } = await page('/app/perfil')
  await view.get('form').trigger('submit'); await flushPromises()
  expect(fetch).toHaveBeenCalledTimes(4)
  expect(view.get('#profile-nombre').attributes('aria-invalid')).toBe('true')
  expect(view.get('#profile-nombre').attributes('aria-describedby')).toBe('error-nombre')
  expect(view.get('#error-nombre').text()).toBe('Completa este campo con un valor válido.')
})
it('saves full profile without sending identity or trusting a completeness flag', async () => {
  const { view, fetch, store, router } = await page('/app/perfil')
  await fill(view); await view.get('form').trigger('submit'); await flushPromises()
  const put = fetch.mock.calls.find(([, init]) => init?.method === 'PUT')!
  expect(JSON.parse(put[1]!.body as string)).toEqual(input)
  expect(store.profile?.perfilCompleto).toBe(true)
  expect(router.currentRoute.value.path).toBe('/app')
  expect(view.find('.profile-invitation').exists()).toBe(false)
  expect(view.get('.app-toast').text()).toBe('Cambios guardados correctamente')
})
it('populates existing complete profile and does not invite onboarding', async () => {
  const { view, router } = await page('/app/perfil', network(complete))
  expect((view.get('#profile-nombre').element as HTMLInputElement).value).toBe('Ana')
  expect(view.text()).toContain('Volver al inicio')
  await router.push('/app'); await flushPromises()
  expect(view.find('.profile-invitation').exists()).toBe(false)
})
it('selects and deselects several goals with visible checked states', async () => {
  const { view, router, fetch } = await page('/app/perfil')
  await fill(view)
  const choices = view.findAll('.goal-choice input')
  await choices[1]!.setValue(true)
  expect(view.findAll('.goal-choice.selected')).toHaveLength(2)
  expect((choices[0]!.element as HTMLInputElement).checked).toBe(true)
  expect((choices[1]!.element as HTMLInputElement).checked).toBe(true)
  await choices[0]!.setValue(false)
  expect(view.findAll('.goal-choice.selected')).toHaveLength(1)
  await view.get('form').trigger('submit'); await flushPromises()
  const put = fetch.mock.calls.find(([, init]) => init?.method === 'PUT')!
  expect(JSON.parse(put[1]!.body as string).idsObjetivos).toEqual([2])
  expect(router.currentRoute.value.path).toBe('/app')
})
it('requires at least one goal and announces the error on the selection group', async () => {
  const { view, fetch } = await page('/app/perfil')
  await fill(view); await view.get('.goal-choice input').setValue(false)
  await view.get('form').trigger('submit'); await flushPromises()
  expect(view.get('#profile-idsObjetivos').attributes('aria-invalid')).toBe('true')
  expect(view.get('#error-idsObjetivos').text()).toBe('Selecciona al menos un objetivo.')
  expect(fetch.mock.calls.some(([, init]) => init?.method === 'PUT')).toBe(false)
})
it('restores multiple saved goals and redirects after editing an existing profile', async () => {
  const existing = { ...complete, objetivos: [...complete.objetivos, { idObjetivo: 2, nombre: 'AUMENTAR_FUERZA' }] }
  const { view, router } = await page('/app/perfil', network(existing))
  expect(view.findAll('.goal-choice.selected')).toHaveLength(2)
  await view.get('#profile-nombre').setValue('Ana María')
  await view.get('#profile-genero').setValue('HOMBRE')
  await view.get('form').trigger('submit'); await flushPromises()
  expect(router.currentRoute.value.path).toBe('/app')
  expect(view.get('.app-toast').text()).toBe('Cambios guardados correctamente')
})
it.each([409, 400, 503])('retains form and shows translated API error %i', async status => {
  const normal = network()
  const fetch = vi.fn((url: string, init?: RequestInit) => init?.method === 'PUT' ? Promise.resolve(reply({}, status)) : normal(url, init))
  const { view, router } = await page('/app/perfil', fetch)
  await fill(view); await view.get('form').trigger('submit'); await flushPromises()
  expect(view.get('[role="alert"]').text()).toContain(status === 409 ? 'nombre de usuario ya está en uso' : status === 400 ? 'Revisa los datos' : 'No pudimos guardar')
  expect((view.get('#profile-nombre').element as HTMLInputElement).value).toBe('Ana')
  expect(router.currentRoute.value.path).toBe('/app/perfil')
  expect(view.find('.app-toast').exists()).toBe(false)
})
it('loading failures allow retry without logging the user out', async () => {
  const base = network()
  let failed = false
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    if (!failed && url.endsWith('/api/v1/perfil')) { failed = true; throw new TypeError('offline') }
    return base(url, init)
  })
  const { view, auth } = await page('/app/perfil', fetch)
  expect(view.get('[role="alert"]').text()).toContain('No pudimos cargar')
  expect(auth.authenticated).toBe(true)
  await view.get('[role="alert"] button').trigger('click'); await flushPromises()
  expect(view.find('form').exists()).toBe(true)
})
it('protects direct navigation to profile', async () => {
  const { router, fetch } = await page('/app/perfil', network(), false)
  expect(router.currentRoute.value.path).toBe('/login'); expect(fetch).not.toHaveBeenCalled()
})
it('clears profile and deferred state on logout and navigates to login', async () => {
  const { view, store, auth, router } = await page('/app/perfil', network(complete))
  store.deferred = true
  await view.findAll('button').find(button => button.text() === 'Cerrar sesión')!.trigger('click'); await flushPromises()
  expect(auth.authenticated).toBe(false); expect(store.profile).toBeNull(); expect(store.deferred).toBe(false)
  expect(router.currentRoute.value.path).toBe('/login')
})
it('does not restore private profile from a late response after logout', async () => {
  const auth = useAuthStore(); auth.user = user; auth.accessToken = 'test-access'
  let finish!: (value: Response) => void
  vi.stubGlobal('fetch', vi.fn(() => new Promise<Response>(resolve => { finish = resolve })))
  const store = useProfileStore(); const pending = store.load(); auth.clearSession(); finish(reply(complete)); await pending
  expect(store.profile).toBeNull(); expect(store.loading).toBe(false)
})
it('switches labels, goals and gender options to English', async () => {
  i18n.global.locale.value = 'en'
  const { view } = await page('/app/perfil')
  expect(view.get('h1').text()).toBe('Your profile')
  expect(view.get('label[for="profile-nombre"]').text()).toBe('First names')
  expect(view.get('#profile-idsObjetivos').text()).toContain('Gain muscle mass')
  expect(view.findAll('#profile-genero option').map(option => option.text())).toEqual(['Select an option', 'Man', 'Woman'])
})
it.each([null, 'NO_ESPECIFICADO', 'NO_BINARIO', 'OTRO'])('invites an existing profile with gender %s to choose without blocking access', async genero => {
  const { view, router, store, fetch } = await page('/app', network({ ...complete, genero }))
  expect(view.find('.today-panel').exists()).toBe(true)
  expect(view.find('.profile-invitation').exists()).toBe(true)
  await router.push('/app/perfil'); await flushPromises()
  expect(store.profile?.genero).toBe(genero)
  expect((view.get('#profile-genero').element as HTMLSelectElement).selectedIndex).toBe(0)
  await view.get('form').trigger('submit'); await flushPromises()
  expect(view.get('#error-genero').text()).toBe('Selecciona Hombre o Mujer.')
  expect(fetch.mock.calls.some(([, init]) => init?.method === 'PUT')).toBe(false)
})

it('validates dates, physical limits, aliases, experience and weekly availability', () => {
  const today = new Date(2026, 10, 9)
  expect(profileErrors(input, today)).toEqual({})
  for (const fechaNacimiento of ['2026-11-10', '1800-01-01', '2000-02-30', '']) expect(profileErrors({ ...input, fechaNacimiento }, today).fechaNacimiento).toBeDefined()
  const invalid = profileErrors({ ...input, nombreUsuario: 'a!', pesoKg: -1, estaturaCm: 301, disponibilidadSemanal: 8, nivelExperiencia: 'EXPERTO' }, today)
  expect(Object.keys(invalid).sort()).toEqual(['disponibilidadSemanal', 'estaturaCm', 'nivelExperiencia', 'nombreUsuario', 'pesoKg'])
})
it('shows loading state while profile is pending', async () => {
  let finish!: (value: Response) => void
  const normal = network()
  const fetch = vi.fn((url: string, init?: RequestInit) => url.endsWith('/perfil') ? new Promise<Response>(resolve => { finish = resolve }) : normal(url, init))
  const { view } = await page('/app/perfil', fetch)
  expect(view.get('[role="status"]').text()).toBe('Cargando tu perfil…')
  finish(reply(empty)); await flushPromises(); expect(view.find('form').exists()).toBe(true)
})
it('shows one toast only after navigation and clears it after four seconds across remounts', async () => {
  const { view, router, store } = await page('/app/perfil')
  const toast = useToastStore()
  router.beforeEach(to => {
    if (to.path === '/app') {
      expect(store.profile?.perfilCompleto).toBe(true)
      expect(toast.message).toBe('')
    }
  })
  expect(view.find('.app-toast').exists()).toBe(false)
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] })
  await fill(view); await view.get('form').trigger('submit'); await flushPromises()
  expect(router.currentRoute.value.path).toBe('/app')
  expect(view.findAll('.app-toast')).toHaveLength(1)
  expect(view.get('.toast-region').attributes('aria-live')).toBe('polite')
  await vi.advanceTimersByTimeAsync(2000)
  toast.show('profile.savedToast')
  view.vm.$forceUpdate(); await flushPromises()
  expect(view.findAll('.app-toast')).toHaveLength(1)
  await router.push('/app/perfil'); await flushPromises()
  expect(view.findAll('.app-toast')).toHaveLength(1)
  await vi.advanceTimersByTimeAsync(2000)
  expect(view.find('.app-toast').exists()).toBe(false)
  expect(toast.message).toBe('')
})
it.each([['es', 'Cambios guardados correctamente'], ['en', 'Changes saved successfully']] as const)('shows saved toast in %s', async (locale, text) => {
  i18n.global.locale.value = locale
  const { view } = await page('/app/perfil', network(complete))
  await view.get('form').trigger('submit'); await flushPromises()
  expect(view.get('.app-toast').text()).toBe(text)
})
it('clears success notifications when logging out', async () => {
  const { view, auth } = await page('/app/perfil')
  useToastStore().show('profile.savedToast'); await flushPromises()
  auth.clearSession(); await flushPromises()
  expect(view.find('.app-toast').exists()).toBe(false)
})


it('keeps profile personal and opens training and account options from Preferences', async () => {
  const { view, router } = await page('/app/perfil', network(complete))
  expect(view.find('.profile-form').exists()).toBe(true)
  expect(view.find('details').exists()).toBe(false)
  expect(view.text()).not.toContain('Vincular cuenta de Google')
  await view.get('.preferences-trigger').trigger('click')
  const settings = view.get('.preferences-popover a[href="/app/preferencias"]')
  await settings.trigger('click')
  await flushPromises()
  expect(router.currentRoute.value.path).toBe('/app/preferencias')
  expect(view.find('.preferences-popover').exists()).toBe(false)
  expect(view.findAll('details')).toHaveLength(2)
  expect(view.get('#account-access').text()).toBe('Cuenta y acceso')
  await view.get('section[aria-labelledby="account-access"] button').trigger('click')
  expect(view.getComponent(GoogleSignIn).props('linking')).toBe(true)
})

it('loads and saves voluntary training preferences without submitting the main profile', async () => {
  const standard = network(complete)
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    if (url.endsWith('/metadata')) return reply({ grupos: [], equipamientos: [{ id: 3, codigo: 'BARRA', nombre: 'Barra' }] })
    if (url.endsWith('/perfil/web/entrenamiento')) return reply(init?.method === 'PUT'
      ? JSON.parse(init.body as string) : { inicioGradual: false, limitarEquipo: false, equipos: [] })
    return standard(url, init)
  })
  const { view } = await page('/app/preferencias', fetch)
  const details = view.get('details')
  details.element.setAttribute('open', '')
  await details.trigger('toggle'); await flushPromises()
  const selections = details.findAll('input[type="checkbox"]')
  await selections[0]!.setValue(true)
  await selections[1]!.setValue(true)
  await details.findAll('input[type="checkbox"]')[2]!.setValue(true)
  await details.get('form').trigger('submit'); await flushPromises()
  const writes = fetch.mock.calls.filter(([, init]) => init?.method === 'PUT')
  expect(writes).toHaveLength(1)
  expect(writes[0]![0]).toContain('/perfil/web/entrenamiento')
  expect(JSON.parse(writes[0]![1]!.body as string)).toEqual({ inicioGradual: true, limitarEquipo: true, equipos: [3] })
  expect(details.get('[role="status"]').text()).toBe('Cambios guardados correctamente')
})

it.each([['es', 'Ejercicios que ya conoces'], ['en', 'Exercises you know']] as const)('saves optional exercise declarations and withdraws them in %s', async (locale, title) => {
  i18n.global.locale.value = locale
  let stored: unknown[] = []
  const standard = network(complete)
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    if (url.endsWith('/metadata')) return reply({ grupos: [], equipamientos: [{ id: 3, codigo: 'BARRA', nombre: 'Barra' }] })
    if (url.endsWith('/perfil/web/evaluacion')) {
      if (init?.method === 'PUT') stored = JSON.parse(init.body as string).ejercicios
      return reply({ ejercicios: stored, catalogo: [{ id: 2, nombre: 'Press banca', nombreEn: 'Bench press', equipos: [3] }] })
    }
    return standard(url, init)
  })
  const { view } = await page('/app/preferencias', fetch)
  expect(view.text()).toContain(title)
  const details = view.get('.training-assessment')
  details.element.setAttribute('open', '')
  await details.trigger('toggle'); await flushPromises()
  await details.get('#assessment-exercise').setValue('2')
  await details.get('.assessment-add button').trigger('click')
  await details.get('.assessment-experience').setValue('PUEDO')
  await details.get('.assessment-avoid').setValue(true)
  await details.get('.assessment-device').setValue('3')
  await details.get('.assessment-identity').setValue('Barra A')
  await details.get('.assessment-fit').setValue('INCOMPATIBLE')
  await details.get('form').trigger('submit'); await flushPromises()
  expect(stored).toEqual([{ idEjercicio: 2, experiencia: 'PUEDO', evitar: true,
    equipo: { idEquipamiento: 3, identificacion: 'Barra A', ajuste: 'INCOMPATIBLE' } }])
  expect(fetch.mock.calls.filter(([, init]) => init?.method === 'PUT')).toHaveLength(1)
  await details.get('.assessment-entry button').trigger('click')
  await details.get('form').trigger('submit'); await flushPromises()
  expect(stored).toEqual([])
  expect(view.find('#profile-genero').exists()).toBe(false)
})
it('preserves assessment entries on failed save and allows retry', async () => {
  const standard = network(complete)
  let fail = true
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    if (url.endsWith('/metadata')) return reply({ grupos: [], equipamientos: [] })
    if (url.endsWith('/perfil/web/evaluacion')) {
      if (init?.method === 'PUT' && fail) return reply({ detail: 'Test error' }, 400)
      return reply({ ejercicios: init?.method === 'PUT' ? JSON.parse(init.body as string).ejercicios : [], catalogo: [{ id: 2, nombre: 'Flexiones', nombreEn: 'Push-ups', equipos: [] }] })
    }
    return standard(url, init)
  })
  const { view } = await page('/app/preferencias', fetch)
  const details = view.get('.training-assessment')
  details.element.setAttribute('open', '')
  await details.trigger('toggle'); await flushPromises()
  await details.get('#assessment-exercise').setValue('2')
  await details.get('.assessment-add button').trigger('click')
  await details.get('.assessment-experience').setValue('VARIANTE')
  await details.get('form').trigger('submit'); await flushPromises()
  expect(details.find('[role=alert]').exists()).toBe(true)
  expect(details.findAll('.assessment-entry')).toHaveLength(1)
  expect((details.get('.assessment-experience').element as HTMLSelectElement).value).toBe('VARIANTE')
  fail = false
  await details.get('form').trigger('submit'); await flushPromises()
  expect(details.text()).toContain('Cambios guardados correctamente')
})
