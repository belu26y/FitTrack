import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import { i18n } from '../i18n'
import { useAuthStore } from '../stores/auth'
import { useToastStore } from '../stores/toast'
import { sessionGuard } from '../router'
import ExercisesView from '../views/ExercisesView.vue'
import ExerciseDetailView from '../views/ExerciseDetailView.vue'
import ExerciseForm from '../components/ExerciseForm.vue'
import ExerciseVisual from '../components/ExerciseVisual.vue'
import { automaticIcon, exerciseIcons } from '../types/exercise-icons'
import { exerciseErrors, type Exercise, type ExerciseInput } from '../api/exercises'

const group = { id: 1, codigo: 'PECHO', nombre: 'Pecho' }
const equipment = { id: 2, codigo: 'BARRA', nombre: 'Barra' }
const meta = { grupos: [group, { id: 3, codigo: 'HOMBROS', nombre: 'Hombros' }], equipamientos: [equipment] }
const exercise: Exercise = { id: 5, nombre: 'Press banca', descripcion: 'Descripción', instrucciones: 'Controla la barra.', dificultad: 'INTERMEDIO', origen: 'SISTEMA', editable: false, principales: [group], secundarios: [], equipamientos: [equipment], multimedia: [] }
const input: ExerciseInput = { nombre: 'Mi ejercicio', descripcion: '', instrucciones: '', dificultad: 'PRINCIPIANTE', principales: [1], secundarios: [], equipamientos: [2], multimedia: [] }
const reply = (data: unknown, status = 200) => new Response(status === 204 ? null : JSON.stringify(data), { status })
let wrapper: VueWrapper | undefined
beforeEach(() => { setActivePinia(createPinia()); i18n.global.locale.value = 'es' })
afterEach(() => { wrapper?.unmount(); wrapper = undefined; useToastStore().clear(); vi.restoreAllMocks() })
function network(custom = false) {
  return vi.fn(async (url: string, init?: RequestInit) => {
    if (url.endsWith('/no-leidas')) return reply({ noLeidas: 0 })
    if (url.endsWith('/metadata')) return reply(meta)
    if (url.endsWith('/logout')) return reply(null, 204)
    if (init?.method === 'DELETE') return reply(null, 204)
    if (init?.method === 'PUT' || init?.method === 'POST') return reply({ ...exercise, ...JSON.parse(init.body as string), principales: [group], equipamientos: [equipment], editable: true, origen: 'PERSONALIZADO' })
    if (url.includes('/ejercicios?')) return reply({ contenido: [exercise], total: 25, pagina: Number(new URL(url).searchParams.get('pagina')), tamano: 12 })
    return reply({ ...exercise, editable: custom, origen: custom ? 'PERSONALIZADO' : 'SISTEMA' })
  })
}
async function page(path = '/app/ejercicios', fetch = network(), authenticated = true) {
  vi.stubGlobal('fetch', fetch)
  const auth = useAuthStore()
  if (authenticated) { auth.user = { idUsuario: 1, correo: 'test@example.test', rol: 'USUARIO' }; auth.accessToken = 'ACCESS' }
  const router = createRouter({ history: createMemoryHistory(), routes: [
    { path: '/app/ejercicios', component: ExercisesView, meta: { requiresAuth: true } },
    { path: '/app/ejercicios/nuevo', name: 'exercise-new', component: ExerciseDetailView, meta: { requiresAuth: true } },
    { path: '/app/ejercicios/:id', component: ExerciseDetailView, meta: { requiresAuth: true } },
    { path: '/app', component: { template: '<p>Dashboard</p>' } },
    { path: '/app/perfil', component: { template: '<p>Profile</p>' } },
    { path: '/app/:pathMatch(.*)*', component: { template: '<p>Module</p>' }, meta: { requiresAuth: true } },
    { path: '/login', name: 'login', component: { template: '<p>Login</p>' } },
  ] })
  router.beforeEach(sessionGuard(auth)); await router.push(path); await router.isReady()
  wrapper = mount({ template: '<RouterView />' }, { global: { plugins: [router, i18n] } }); await flushPromises()
  return { view: wrapper, router, auth, fetch }
}
async function fill(view: VueWrapper) {
  await view.get('#exercise-nombre').setValue('Mi ejercicio')
  await view.get('#exercise-principales input').setValue(true)
  await view.get('#exercise-equipamientos input').setValue(true)
}
function button(view: VueWrapper, text: string) { return view.findAll('button').find(b => b.text() === text)! }

it.each(['es', 'en'] as const)('puts Other last and keeps multiple selections in %s', async locale => {
  i18n.global.locale.value = locale
  const base = network()
  const fetch = vi.fn((url: string, init?: RequestInit) => url.endsWith('/metadata')
    ? Promise.resolve(reply({ ...meta, equipamientos: [
      { id: 4, codigo: 'OTRO', nombre: 'Otro' }, equipment, { id: 6, codigo: 'BANCO', nombre: 'Banco' },
    ] }))
    : base(url, init))
  const { view } = await page('/app/ejercicios/nuevo', fetch)
  const options = view.findAll<HTMLInputElement>('#exercise-equipamientos input')
  expect(options.map(option => option.element.value)).toEqual(['2', '6', '4'])
  expect(view.findAll('#exercise-equipamientos label').at(-1)?.text()).toBe(locale === 'es' ? 'Otro' : 'Other')
  await fill(view)
  await options[1]!.setValue(true)
  await view.get('form').trigger('submit'); await flushPromises()
  const write = fetch.mock.calls.find(([, request]) => request?.method === 'POST')!
  expect(JSON.parse(write[1]!.body as string).equipamientos).toEqual([2, 6])
})

it('loads paginated cards with Bearer and a visual fallback', async () => {
  const { view, fetch } = await page()
  expect(view.text()).toContain('25 ejercicios'); expect(view.findAll('.exercise-card')).toHaveLength(1)
  expect(view.get('.exercise-visual svg').attributes('aria-label')).toBe('Pecho')
  expect(new Headers(fetch.mock.calls[0]![1]?.headers).get('Authorization')).toBe('Bearer ACCESS')
  expect(view.find('a[href="/app/ejercicios/5"]').exists()).toBe(true)
})
it('searches on submit and combines all filters', async () => {
  const { view, fetch } = await page()
  await view.get('#exercise-search').setValue('PRESS')
  await view.get('#filter-group').setValue('1'); await flushPromises()
  await view.get('#filter-equipment').setValue('2'); await flushPromises()
  await view.get('#filter-difficulty').setValue('INTERMEDIO'); await flushPromises()
  await view.get('#filter-origin').setValue('SISTEMA'); await view.get('form').trigger('submit'); await flushPromises()
  const url = new URL(fetch.mock.calls.at(-1)![0])
  expect(Object.fromEntries(url.searchParams)).toMatchObject({ texto: 'PRESS', grupo: '1', equipamiento: '2', dificultad: 'INTERMEDIO', origen: 'SISTEMA', pagina: '0' })
})
it('pages results and resets page when filters change', async () => {
  const { view, fetch } = await page()
  await button(view, 'Siguiente').trigger('click'); await flushPromises()
  expect(view.text()).toContain('Página 2 de 3'); expect(fetch.mock.calls.at(-1)![0]).toContain('pagina=1')
  await view.get('#filter-group').setValue('1'); await flushPromises()
  expect(fetch.mock.calls.at(-1)![0]).toContain('pagina=0')
  await button(view, 'Limpiar filtros').trigger('click'); await flushPromises()
  expect(fetch.mock.calls.at(-1)![0]).not.toContain('grupo=')
})
it('shows empty results', async () => {
  const fetch = network(); fetch.mockImplementation(async url => reply(url.endsWith('/metadata') ? meta : { contenido: [], total: 0, pagina: 0, tamano: 12 }))
  const { view } = await page('/app/ejercicios', fetch)
  expect(view.text()).toContain('No hay ejercicios'); expect(view.find('.exercise-pagination').exists()).toBe(false)
})
it('reports API errors and retries', async () => {
  const fetch = network(); fetch.mockImplementationOnce(async () => reply(meta)); fetch.mockImplementationOnce(async () => reply({}, 500))
  const { view } = await page('/app/ejercicios', fetch)
  expect(view.get('[role="alert"]').text()).toContain('No se pudieron cargar')
  await button(view, 'Reintentar').trigger('click'); await flushPromises(); expect(view.find('.exercise-card').exists()).toBe(true)
})
it('system detail is read-only and shows muscles, equipment and instructions', async () => {
  const { view } = await page('/app/ejercicios/5')
  expect(view.text()).toContain('Controla la barra.'); expect(view.text()).toContain('Pecho'); expect(view.text()).toContain('Barra')
  expect(view.findAll('button').some(b => b.text() === 'Editar ejercicio')).toBe(false)
})
it('private or missing detail gives a safe error', async () => {
  const { view } = await page('/app/ejercicios/5', vi.fn(async () => reply({}, 404)))
  expect(view.get('[role="alert"]').text()).toContain('Ejercicio no disponible')
  expect(view.find('.exercise-detail').exists()).toBe(false)
})
it('creates a custom exercise without a client user id', async () => {
  const { view, fetch, router } = await page('/app/ejercicios/nuevo')
  await fill(view); await view.get('form').trigger('submit'); await flushPromises()
  const call = fetch.mock.calls.find(c => c[1]?.method === 'POST')!
  expect(JSON.parse(call[1]!.body as string)).toMatchObject(input)
  expect(call[1]!.body).not.toContain('idUsuario'); expect(router.currentRoute.value.path).toBe('/app/ejercicios/5')
  expect(view.text()).toContain('Ejercicio guardado correctamente')
})
it('validates, saves, reopens and removes the custom equipment name', async () => {
  const other = { id: 4, codigo: 'OTRO', nombre: 'Otro' }
  const base = network(true)
  let stored: Exercise = { ...exercise, editable: true, origen: 'PERSONALIZADO' }
  const fetch = vi.fn(async (url: string, init?: RequestInit) => {
    const path = new URL(url).pathname
    if (path.endsWith('/metadata')) return reply({ ...meta, equipamientos: [other, equipment] })
    if (init?.method === 'POST' || init?.method === 'PUT') {
      const draft: ExerciseInput = JSON.parse(init.body as string)
      stored = { ...stored, nombre: draft.nombre, descripcion: draft.descripcion, otroEquipamiento: draft.otroEquipamiento ?? null,
        equipamientos: [equipment, other].filter(option => draft.equipamientos.includes(option.id)) }
      return reply(stored)
    }
    if (path.endsWith('/ejercicios/5')) return reply(stored)
    return base(url, init)
  })
  const { view, router } = await page('/app/ejercicios/nuevo', fetch)
  await fill(view)
  expect(view.find('#exercise-other-equipment').exists()).toBe(false)
  await view.get('#exercise-equipamientos input[value="4"]').setValue(true)
  const field = view.get<HTMLInputElement>('#exercise-other-equipment')
  expect(field.attributes('placeholder')).toBe('Escribe el nombre del equipamiento')
  for (const invalid of ['   ', ' Barra ', ' Barbell ', 'x'.repeat(101)]) {
    await field.setValue(invalid)
    await view.get('form').trigger('submit')
    expect(view.get('#error-other-equipment').text()).toContain('100 caracteres')
  }
  expect(fetch.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(false)
  await field.setValue('  Trineo   de arrastre ')
  await view.get('#exercise-descripcion').setValue('Empuja con control.')
  await view.get('form').trigger('submit'); await flushPromises()
  expect(stored.otroEquipamiento).toBe('Trineo de arrastre')
  expect(stored.equipamientos.map(e => e.id)).toEqual([2, 4])
  expect(view.get('dl').text()).toContain('Barra, Otro (Trineo de arrastre)')
  await router.push('/app/ejercicios'); await router.push('/app/ejercicios/5'); await flushPromises()
  expect(view.findAll('.exercise-detail h2 ~ p').map(p => p.text())).toEqual(expect.arrayContaining([
    'Empuja con control.', 'Equipamiento: Otro (Trineo de arrastre)',
  ]))
  i18n.global.locale.value = 'en'; await flushPromises()
  expect(view.get('dl').text()).toContain('Barbell, Other (Trineo de arrastre)')
  expect(view.get('.exercise-detail').text()).toContain('Equipment: Other (Trineo de arrastre)')
  i18n.global.locale.value = 'es'; await flushPromises()
  await button(view, 'Editar ejercicio').trigger('click'); await flushPromises()
  expect(view.get<HTMLInputElement>('#exercise-other-equipment').element.value).toBe('Trineo de arrastre')
  await view.get('#exercise-other-equipment').setValue('Landmine')
  await view.get('form').trigger('submit'); await flushPromises()
  expect(stored.otroEquipamiento).toBe('Landmine')
  expect(stored.descripcion).toBe('Empuja con control.')
  expect(view.get('.exercise-detail').text()).toContain('Equipamiento: Otro (Landmine)')
  await button(view, 'Editar ejercicio').trigger('click'); await flushPromises()
  await view.get('#exercise-equipamientos input[value="4"]').setValue(false)
  expect(view.find('#exercise-other-equipment').exists()).toBe(false)
  await view.get('form').trigger('submit'); await flushPromises()
  const write = fetch.mock.calls.filter(([, init]) => init?.method === 'PUT').at(-1)!
  expect(JSON.parse(write[1]!.body as string)).not.toHaveProperty('otroEquipamiento')
  expect(stored.equipamientos.map(e => e.id)).toEqual([2])
  expect(view.get('dl').text()).not.toContain('Landmine')
  stored = { ...stored, equipamientos: [equipment, other] }
  await router.push('/app/ejercicios'); await router.push('/app/ejercicios/5'); await flushPromises()
  expect(view.get('dl').text()).toContain('Barra, Otro')
  expect(view.get('dl').text()).not.toContain('Otro (')
  expect(view.get('.exercise-detail').text()).not.toContain('Equipamiento:')
})
it('validates required fields before sending and disallows overlapping muscles', async () => {
  const { view, fetch } = await page('/app/ejercicios/nuevo')
  await view.get('form').trigger('submit'); await flushPromises()
  expect(fetch).toHaveBeenCalledTimes(2); expect(view.get('#exercise-nombre').attributes('aria-invalid')).toBe('true')
  await view.get('#exercise-principales input').setValue(true)
  expect(view.get('#exercise-secundarios input').attributes('disabled')).toBeDefined()
})
it('reports an unconfirmed custom equipment name and retries without creating a duplicate', async () => {
  const other = { id: 4, codigo: 'OTRO', nombre: 'Otro' }
  const base = network()
  const fetch = vi.fn((url: string, init?: RequestInit) => url.endsWith('/metadata')
    ? Promise.resolve(reply({ ...meta, equipamientos: [equipment, other] }))
    : init?.method === 'POST' ? Promise.resolve(reply({ ...exercise, equipamientos: [equipment, other] }, 201)) : base(url, init))
  const { view, router } = await page('/app/ejercicios/nuevo', fetch)
  await fill(view)
  await view.get('#exercise-equipamientos input[value="4"]').setValue(true)
  await view.get('#exercise-other-equipment').setValue('Máquina de glúteos')
  await view.get('form').trigger('submit'); await flushPromises()
  expect(view.get('[role="alert"]').text()).toContain('No pudimos confirmar que se guardó el nombre')
  expect(view.text()).not.toContain('Ejercicio guardado correctamente')
  expect(router.currentRoute.value.path).toBe('/app/ejercicios/nuevo')
  await view.get('form').trigger('submit'); await flushPromises()
  expect(fetch.mock.calls.filter(([, init]) => init?.method === 'POST')).toHaveLength(1)
  expect(fetch.mock.calls.find(([, init]) => init?.method === 'PUT')?.[0]).toMatch(/\/ejercicios\/5$/)
})
it('edits an owned exercise and uses PUT', async () => {
  const { view, fetch } = await page('/app/ejercicios/5', network(true))
  await button(view, 'Editar ejercicio').trigger('click'); await flushPromises()
  await view.get('#exercise-nombre').setValue('Nuevo nombre'); await view.get('form').trigger('submit'); await flushPromises()
  expect(fetch.mock.calls.find(c => c[1]?.method === 'PUT')?.[1]?.body).toContain('Nuevo nombre')
  expect(view.findComponent(ExerciseForm).exists()).toBe(false)
})
it('archives only after confirmation then returns to catalog', async () => {
  const { view, router, fetch } = await page('/app/ejercicios/5', network(true))
  await button(view, 'Archivar ejercicio').trigger('click')
  expect(fetch.mock.calls.some(c => c[1]?.method === 'DELETE')).toBe(false)
  await button(view, 'Confirmar archivo').trigger('click'); await flushPromises()
  expect(fetch.mock.calls.some(c => c[1]?.method === 'DELETE')).toBe(true); expect(router.currentRoute.value.path).toBe('/app/ejercicios')
})
it('shows duplicate save errors without losing form values', async () => {
  const focus = vi.spyOn(HTMLElement.prototype, 'focus')
  const fetch = network(); const original = fetch.getMockImplementation()!
  fetch.mockImplementation((url, init) => init?.method === 'POST' ? Promise.resolve(reply({}, 409)) : original(url, init))
  const { view } = await page('/app/ejercicios/nuevo', fetch)
  await fill(view); await view.get('form').trigger('submit'); await flushPromises()
  expect(view.get('[role="alert"]').text()).toContain('Ya existe'); expect((view.get('#exercise-nombre').element as HTMLInputElement).value).toBe('Mi ejercicio')
  expect(focus.mock.instances.at(-1)).toBe(view.get('[role=alert]').element)
})

it('disables Save, shows loading and prevents double submission while the request is pending', async () => {
  let finish!: (value: Response) => void
  const fetch = network(), original = fetch.getMockImplementation()!
  fetch.mockImplementation((url, init) => init?.method === 'POST' ? new Promise<Response>(resolve => { finish = resolve }) : original(url, init))
  const { view, router } = await page('/app/ejercicios/nuevo', fetch)
  await fill(view); await view.get('form').trigger('submit')
  expect(view.get('button[type=submit]').attributes('disabled')).toBeDefined()
  expect(view.get('button[type=submit]').text()).toBe('Guardando…')
  expect(view.get('form').attributes('aria-busy')).toBe('true')
  await view.get('form').trigger('submit')
  expect(fetch.mock.calls.filter(c => c[1]?.method === 'POST')).toHaveLength(1)
  finish(reply({ ...exercise, editable: true }, 201)); await flushPromises()
  expect(router.currentRoute.value.path).toBe('/app/ejercicios/5')
  expect(view.text()).toContain('Ejercicio guardado correctamente')
})
it.each([{}, { id: 0 }, { id: '5' }])('rejects an unconfirmed response without a valid exercise ID: %j', async result => {
  const fetch = network(), original = fetch.getMockImplementation()!
  fetch.mockImplementation((url, init) => init?.method === 'POST' ? Promise.resolve(reply(result, 201)) : original(url, init))
  const { view, router } = await page('/app/ejercicios/nuevo', fetch)
  await fill(view); await view.get('form').trigger('submit'); await flushPromises()
  expect(router.currentRoute.value.path).toBe('/app/ejercicios/nuevo')
  expect(view.get('[role=alert]').text()).toContain('no devolvió un ID válido')
  expect(view.text()).not.toContain('Ejercicio guardado correctamente')
  expect(fetch.mock.calls.some(c => c[0].endsWith('/imagen'))).toBe(false)
})
it('reports a network failure while keeping data and enabling retry', async () => {
  const fetch = network(), original = fetch.getMockImplementation()!
  fetch.mockImplementation((url, init) => init?.method === 'POST' ? Promise.reject(new TypeError('offline')) : original(url, init))
  const { view } = await page('/app/ejercicios/nuevo', fetch)
  await fill(view); await view.get('form').trigger('submit'); await flushPromises()
  expect(view.get('[role=alert]').text()).toContain('Revisa tu conexión')
  expect((view.get('#exercise-nombre').element as HTMLInputElement).value).toBe('Mi ejercicio')
  expect(view.get('button[type=submit]').attributes('disabled')).toBeUndefined()
})
it('creates, waits for image upload, then opens detail with success feedback', async () => {
  vi.stubGlobal('URL', class extends URL { static createObjectURL = vi.fn(() => 'blob:preview'); static revokeObjectURL = vi.fn() })
  const fetch = network(), original = fetch.getMockImplementation()!
  const recursoUrl = '/api/v1/ejercicios/5/imagenes/11111111-1111-1111-1111-111111111111.png'
  let finishUpload!: (value: Response) => void
  fetch.mockImplementation((url, init) => url.endsWith('/imagen') ? new Promise<Response>(resolve => { finishUpload = resolve }) : original(url, init))
  const { view, router } = await page('/app/ejercicios/nuevo', fetch)
  await fill(view)
  Object.defineProperty(view.get('#exercise-file').element, 'files', { value: [new File(['PNG'], 'photo.png', { type: 'image/png' })] })
  await view.get('#exercise-file').trigger('change'); await view.get('form').trigger('submit'); await flushPromises()
  expect(router.currentRoute.value.path).toBe('/app/ejercicios/nuevo')
  expect(view.get('button[type=submit]').attributes('disabled')).toBeDefined()
  finishUpload(reply({ recursoUrl })); await flushPromises()
  expect(router.currentRoute.value.path).toBe('/app/ejercicios/5')
  expect(view.text()).toContain('Ejercicio guardado correctamente')
  expect(fetch.mock.calls.filter(c => c[1]?.method === 'POST')).toHaveLength(2)
})
it('keeps a known saved ID and shows a partial error for an invalid upload response', async () => {
  vi.stubGlobal('URL', class extends URL { static createObjectURL = vi.fn(() => 'blob:preview'); static revokeObjectURL = vi.fn() })
  const fetch = network(), original = fetch.getMockImplementation()!
  fetch.mockImplementation((url, init) => url.endsWith('/imagen') ? Promise.resolve(reply({})) : original(url, init))
  const { view, router } = await page('/app/ejercicios/nuevo', fetch)
  await fill(view)
  Object.defineProperty(view.get('#exercise-file').element, 'files', { value: [new File(['PNG'], 'photo.png', { type: 'image/png' })] })
  await view.get('#exercise-file').trigger('change'); await view.get('form').trigger('submit'); await flushPromises()
  expect(router.currentRoute.value.path).toBe('/app/ejercicios/nuevo')
  expect(view.get('[role=alert]').text()).toContain('Ejercicio guardado.')
  expect(view.get('.image-recovery a').attributes('href')).toBe('/app/ejercicios/5')
})
it.each(['/app/ejercicios', '/app/ejercicios/5', '/app/ejercicios/nuevo'])('protects route %s', async path => {
  const { router, view } = await page(path, network(), false)
  expect(router.currentRoute.value.path).toBe('/login'); expect(view.text()).toBe('Login')
})
it('logs out from catalog and clears credentials', async () => {
  const { view, auth, router } = await page()
  await button(view, 'Cerrar sesión').trigger('click'); await flushPromises()
  expect(auth.accessToken).toBeNull(); expect(router.currentRoute.value.path).toBe('/login')
})
it.each(['es', 'en'] as const)('supports UI language %s', async locale => {
  i18n.global.locale.value = locale
  const { view } = await page()
  expect(view.get('h1').text()).toBe(locale === 'es' ? 'Catálogo de ejercicios' : 'Exercise catalog')
  expect(view.text()).toContain(locale === 'es' ? 'Intermedio' : 'Intermediate')
})
it.each(['light', 'dark', 'system'])('keeps global theme controls for %s', async theme => {
  const { view } = await page()
  const { usePreferencesStore } = await import('../stores/preferences')
  const store = usePreferencesStore(); store.theme = theme as 'light' | 'dark' | 'system'
  expect(view.findComponent({ name: 'PreferencesControls' }).exists()).toBe(true)
  expect(document.documentElement.dataset.theme).toBe(theme === 'dark' ? 'dark' : 'light')
})
it.each([
  { ...input, nombre: ' ' }, { ...input, principales: [] }, { ...input, secundarios: [1] },
  { ...input, equipamientos: [] }, { ...input, multimedia: [{ tipo: 'IMAGEN' as const, recursoUrl: 'javascript:alert(1)', descripcion: '' }] },
])('rejects invalid exercise input %#', invalid => { expect(exerciseErrors(invalid).length).toBeGreaterThan(0) })
it('accepts valid input and HTTPS media', () => { expect(exerciseErrors({ ...input, multimedia: [{ tipo: 'GIF', recursoUrl: 'https://example.test/demo.gif', descripcion: 'Demo' }] })).toEqual([]) })

it('reloads localized catalog when language changes', async () => {
  const { fetch } = await page()
  i18n.global.locale.value = 'en'; await flushPromises()
  expect(fetch.mock.calls.at(-1)![0]).toContain('idioma=en')
})

it('offers seventeen local icons and persists the selected icon without an image', async () => {
  const { view, fetch } = await page('/app/ejercicios/nuevo')
  expect(view.findAll('.icon-choice')).toHaveLength(18)
  await fill(view); await view.get('input[type=radio][value=MANCUERNAS]').setValue()
  await view.get('form').trigger('submit'); await flushPromises()
  expect(JSON.parse(fetch.mock.calls.find(c => c[1]?.method === 'POST')![1]!.body as string).icono).toBe('MANCUERNAS')
  expect(fetch.mock.calls.some(c => c[0].endsWith('/imagen'))).toBe(false)
})
it('derives muscle, equipment and general icons deterministically', () => {
  expect(exerciseIcons).toHaveLength(17)
  expect(automaticIcon(['ESPALDA'], ['BARRA'])).toBe('ESPALDA')
  expect(automaticIcon(['CUSTOM'], ['SMITH'])).toBe('MAQUINA')
  expect(automaticIcon(['ABDUCTORES'])).toBe('PIERNAS')
  expect(automaticIcon()).toBe('GENERAL')
})
it('uses the selected icon and does not embed external technical references', () => {
  const view = mount(ExerciseVisual, { props: { exercise: { ...exercise, iconoElegido: 'CORE', multimedia: [{ tipo: 'IMAGEN', recursoUrl: 'https://example.test/reference.png', descripcion: '' }] } }, global: { plugins: [i18n] } })
  expect(view.get('svg').attributes('aria-label')).toBe('Core'); expect(view.find('img').exists()).toBe(false); view.unmount()
})
it('opens technical references safely and includes a logical back link', async () => {
  const { view } = await page('/app/ejercicios/5', vi.fn(async () => reply({ ...exercise, multimedia: [{ tipo: 'GIF', recursoUrl: 'https://example.test/tech.gif', descripcion: 'Técnica' }] })))
  expect(view.get('.back-link').attributes('href')).toBe('/app/ejercicios')
  expect(view.get('.tech-resources a').attributes()).toMatchObject({ target: '_blank', rel: 'noopener noreferrer' })
  expect(view.find('iframe').exists()).toBe(false)
})
it('saves an explicit VIDEO technical reference without embedding a player', async () => {
  const { view, fetch } = await page('/app/ejercicios/nuevo')
  await fill(view); await button(view, 'Añadir referencia técnica').trigger('click')
  await view.get('#media-type-0').setValue('VIDEO'); await view.get('#media-url-0').setValue('https://example.test/remo')
  await view.get('#media-description-0').setValue('Técnica de remo unilateral')
  expect(view.get('#media-type-0 option[value=VIDEO]').text()).toBe('Vídeo')
  await view.get('form').trigger('submit'); await flushPromises()
  const body = JSON.parse(fetch.mock.calls.find(c => c[1]?.method === 'POST')![1]!.body as string)
  expect(body.multimedia[0]).toMatchObject({ tipo: 'VIDEO', recursoUrl: 'https://example.test/remo', descripcion: 'Técnica de remo unilateral' })
  expect(view.find('iframe,video,embed').exists()).toBe(false)
})
it('marks the detail image container for full intrinsic-ratio rendering', async () => {
  const { view } = await page('/app/ejercicios/5')
  expect(view.find('.exercise-detail-media .exercise-detail-visual').exists()).toBe(true)
  expect(view.get('.exercise-detail-visual svg').attributes('aria-label')).toBe('Pecho')
})
it('keeps the saved id after a storage error and offers retry without creating duplicates', async () => {
  vi.stubGlobal('URL', URL)
  URL.createObjectURL = vi.fn(() => 'blob:preview'); URL.revokeObjectURL = vi.fn()
  const fetch = network(), original = fetch.getMockImplementation()!
  fetch.mockImplementation((url, init) => url.endsWith('/imagen') ? Promise.resolve(reply({ codigo: 'IMAGEN_ALMACENAMIENTO' }, 500)) : original(url, init))
  const { view } = await page('/app/ejercicios/nuevo', fetch)
  await fill(view)
  Object.defineProperty(view.get('#exercise-file').element, 'files', { value: [new File(['PNG'], 'photo.png', { type: 'image/png' })], configurable: true })
  await view.get('#exercise-file').trigger('change'); await view.get('form').trigger('submit'); await flushPromises()
  expect(view.get('[role=alert]').text()).toContain('El servidor no pudo guardar')
  expect(view.get('.image-recovery a').attributes('href')).toBe('/app/ejercicios/5')
  await view.get('form').trigger('submit'); await flushPromises()
  expect(fetch.mock.calls.filter(c => c[1]?.method === 'POST' && !c[0].endsWith('/imagen'))).toHaveLength(1)
  expect(fetch.mock.calls.filter(c => c[1]?.method === 'PUT')).toHaveLength(1)
  const upload = fetch.mock.calls.find(c => c[0].endsWith('/imagen'))!
  expect(upload[1]?.body).toBeInstanceOf(FormData)
  expect(new Headers(upload[1]?.headers).has('Content-Type')).toBe(false)
})
