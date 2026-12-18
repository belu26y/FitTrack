import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia } from 'pinia'
import { mount, flushPromises, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import AccountView from '../views/AccountView.vue'
import LoginView from '../views/LoginView.vue'
import AdminView from '../views/AdminView.vue'
import VerifyEmailView from '../views/VerifyEmailView.vue'
import ResendVerification from '../components/auth/ResendVerification.vue'
import { i18n } from '../i18n'
import { fragmentToken, validPassword, passwordRequirements } from '../api/account'
import { useAuthStore } from '../stores/auth'
import { router as appRouter, sessionGuard } from '../router'
const token = 'A'.repeat(43)
const password = 'A secure testing phrase1!'
const wrappers: VueWrapper[] = []
const network = vi.fn()
function response(body: unknown = { mensaje: 'processed' }, status = 200) { return new Response(JSON.stringify(body), { status }) }
beforeEach(() => { vi.stubGlobal('fetch', network); network.mockReset(); i18n.global.locale.value = 'es' })
afterEach(() => { wrappers.splice(0).forEach(wrapper => wrapper.unmount()); vi.useRealTimers() })
async function context(path: string) {
  const pinia = createPinia()
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/:pathMatch(.*)*', component: { template: '<div />' } }] })
  await router.push(path)
  return { pinia, router, global: { plugins: [pinia, router, i18n] } }
}
async function account(mode: 'register' | 'recover' | 'reset', hash = '') {
  const ctx = await context('/' + mode + hash)
  const wrapper = mount(AccountView, { props: { mode }, global: ctx.global }); wrappers.push(wrapper); await flushPromises()
  return { ...ctx, wrapper }
}
async function passwords(wrapper: VueWrapper, first = password, second = first) {
  const inputs = wrapper.findAll('input[autocomplete="new-password"]')
  await inputs[0]!.setValue(first); await inputs[1]!.setValue(second)
}
it('renders registration with real labels and new-password fields', async () => {
  const { wrapper } = await account('register')
  expect(wrapper.get('input[type="email"]').attributes('autocomplete')).toBe('email')
  expect(wrapper.findAll('input[autocomplete="new-password"]')).toHaveLength(2)
  expect(wrapper.findComponent({ name: 'PreferencesControls' }).exists()).toBe(true)
})
it('normalizes NFC, counts code points and enforces every category', () => {
  expect(validPassword('Aa1!' + 'a'.repeat(11))).toBe(true)
  expect(validPassword('Aa1' + '😀'.repeat(12))).toBe(true)
  expect(validPassword('a'.repeat(129))).toBe(false)
  expect(validPassword('e\u0301'.repeat(14))).toBe(false)
  expect(validPassword('Aa1!' + 'a'.repeat(124))).toBe(true)
  expect(validPassword('Aa1!' + 'a'.repeat(125))).toBe(false)
  expect(validPassword('ÉtéMuySeguro١٢٣!')).toBe(true)
  expect(validPassword('Aa1abcdefghijkl ')).toBe(false)
  expect(validPassword('Aa1abcdefghijkl\n')).toBe(false)
  expect(validPassword('E\u0301teSeguro12345!')).toBe(true)
  expect(fragmentToken('#token=' + token)).toBe(token)
  expect(fragmentToken('#token=invalid')).toBe('')
})
it('rejects registration confirmation mismatch without network', async () => {
  const { wrapper } = await account('register'); await wrapper.get('input[type="email"]').setValue('test@example.com'); await passwords(wrapper, password, password + 'different')
  await wrapper.get('form').trigger('submit'); expect(wrapper.get('[role="alert"]').text()).toBe(i18n.global.t('account.mismatch')); expect(network).not.toHaveBeenCalled()
})
it('registers exact fields, shows check-email and does not sign in', async () => {
  network.mockResolvedValue(response({ idUsuario: 9, correo: 'test@example.com', estado: 'ACTIVO', rol: 'USUARIO', correoVerificado: false }, 201))
  const { wrapper, pinia } = await account('register'); await wrapper.get('input[type="email"]').setValue('test@example.com'); await passwords(wrapper)
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(network.mock.calls[0]![0]).toContain('/api/v1/usuarios/registro')
  expect(JSON.parse(network.mock.calls[0]![1].body)).toEqual({ correo: 'test@example.com', contrasena: password })
  expect(wrapper.get('[role="status"]').text()).toContain(i18n.global.t('account.registerSuccess'))
  expect(wrapper.findComponent(ResendVerification).exists()).toBe(true)
  expect(useAuthStore(pinia).authenticated).toBe(false); expect(sessionStorage.length).toBe(0)
})
it('does not claim registration succeeded after backend rejection', async () => {
  network.mockResolvedValue(response({}, 409)); const { wrapper } = await account('register')
  await wrapper.get('input[type="email"]').setValue('test@example.com'); await passwords(wrapper)
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(wrapper.find('.account-result').exists()).toBe(false); expect(wrapper.find('[role="alert"]').exists()).toBe(true)
})
it('resends through the real endpoint and applies a 60 second cooldown', async () => {
  const ctx = await context('/login'); const wrapper = mount(ResendVerification, { props: { initialEmail: 'test@example.com' }, global: ctx.global }); wrappers.push(wrapper)
  network.mockResolvedValue(response()); vi.useFakeTimers()
  await wrapper.get('form').trigger('submit'); await vi.advanceTimersByTimeAsync(1)
  expect(network.mock.calls[0]![0]).toContain('/api/v1/usuarios/reenviar-verificacion')
  expect(JSON.parse(network.mock.calls[0]![1].body)).toEqual({ correo: 'test@example.com' })
  expect(wrapper.get('button').attributes('disabled')).toBeDefined(); expect(wrapper.get('[role="status"]').text()).toBe(i18n.global.t('account.resendResult'))
  await vi.advanceTimersByTimeAsync(60000); expect(wrapper.get('button').attributes('disabled')).toBeUndefined()
})
it('does not show resend success on network error', async () => {
  const ctx = await context('/login'); network.mockRejectedValue(new TypeError('offline'))
  const wrapper = mount(ResendVerification, { props: { initialEmail: 'test@example.com' }, global: ctx.global }); wrappers.push(wrapper)
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(wrapper.find('[role="status"]').exists()).toBe(false); expect(wrapper.find('[role="alert"]').exists()).toBe(true)
})
it('verifies fragment token and cleans URL without persisting token', async () => {
  network.mockResolvedValue(response()); const ctx = await context('/verificar-correo.html#token=' + token)
  const wrapper = mount(VerifyEmailView, { global: ctx.global }); wrappers.push(wrapper); await flushPromises()
  expect(network.mock.calls[0]![0]).toContain('/api/v1/usuarios/verificar-correo')
  expect(JSON.parse(network.mock.calls[0]![1].body)).toEqual({ token })
  expect(ctx.router.currentRoute.value.hash).toBe(''); expect(wrapper.text()).toContain(i18n.global.t('account.verifySuccess'))
  expect(sessionStorage.length).toBe(0); expect(JSON.stringify(localStorage)).not.toContain(token)
})
it('verification without token is controlled and makes no request', async () => {
  const ctx = await context('/verificar-correo'); const wrapper = mount(VerifyEmailView, { global: ctx.global }); wrappers.push(wrapper); await flushPromises()
  expect(wrapper.text()).toContain(i18n.global.t('account.tokenInvalid')); expect(network).not.toHaveBeenCalled(); expect(wrapper.findComponent(ResendVerification).exists()).toBe(true)
})
it('verification failure offers resend without exposing backend errors', async () => {
  network.mockResolvedValue(response({ detail: 'internal' }, 400)); const ctx = await context('/verificar-correo#token=' + token)
  const wrapper = mount(VerifyEmailView, { global: ctx.global }); wrappers.push(wrapper); await flushPromises()
  expect(wrapper.text()).toContain(i18n.global.t('account.verifyError')); expect(wrapper.text()).not.toContain('internal')
})
it('recovery uses non-enumerative result for any successful response', async () => {
  for (const correo of ['known@example.com', 'unknown@example.com']) {
    network.mockResolvedValue(response({ mensaje: 'untrusted server wording' }))
    const { wrapper } = await account('recover'); await wrapper.get('input').setValue(correo); await wrapper.get('form').trigger('submit'); await flushPromises()
    expect(wrapper.get('[role="status"]').text()).toContain(i18n.global.t('account.recoverResult'))
    expect(wrapper.text()).not.toContain('untrusted server wording')
    expect(network.mock.lastCall![0]).toContain('/api/v1/usuarios/contrasena/recuperacion/solicitar')
    expect(JSON.parse(network.mock.lastCall![1].body)).toEqual({ correo })
  }
})
it.each(['es', 'en'] as const)('resends recovery to the same address with the configured wait in %s', async locale => {
  i18n.global.locale.value = locale
  vi.useFakeTimers()
  const { wrapper } = await account('recover')
  const button = (key: string) => wrapper.findAll('button').find(item => item.text() === i18n.global.t(key))!
  const email = 'test@example.com'
  network.mockResolvedValueOnce(response({ esperaSegundos: 8 }))
  await wrapper.get('input').setValue(email)
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(button('account.recoverResend').attributes('disabled')).toBeDefined()
  await vi.advanceTimersByTimeAsync(8000)
  let complete!: (result: Response) => void
  network.mockImplementationOnce(() => new Promise<Response>(resolve => { complete = resolve }))
  const resend = button('account.recoverResend')
  ;(resend.element as HTMLButtonElement).click()
  ;(resend.element as HTMLButtonElement).click()
  await flushPromises()
  expect(button('account.recoverSending').attributes('disabled')).toBeDefined()
  expect(network).toHaveBeenCalledTimes(2)
  expect(network.mock.lastCall![0]).toContain('/contrasena/recuperacion/solicitar')
  expect(JSON.parse(network.mock.lastCall![1].body)).toEqual({ correo: email })
  complete(response({ esperaSegundos: 8 })); await flushPromises()
  expect(wrapper.get('.app-toast').text()).toBe(i18n.global.t('account.recoverResent'))
  await button('account.recoverEditEmail').trigger('click')
  expect(wrapper.get<HTMLInputElement>('#account-email').element.value).toBe(email)
  expect(wrapper.get('button[type="submit"]').attributes('disabled')).toBeDefined()
  await wrapper.get('#account-email').setValue('corrected@example.com')
  expect(wrapper.get('button[type="submit"]').attributes('disabled')).toBeUndefined()
})
it('honors Retry-After and shows no resend success on a refusal or network error', async () => {
  vi.useFakeTimers()
  network.mockResolvedValueOnce(response({ esperaSegundos: 2 }))
  const { wrapper } = await account('recover')
  await wrapper.get('input').setValue('test@example.com')
  await wrapper.get('form').trigger('submit'); await flushPromises(); await vi.advanceTimersByTimeAsync(2000)
  const resend = () => wrapper.get('.profile-actions .primary')
  network.mockResolvedValueOnce(new Response(null, { status: 429, headers: { 'Retry-After': '7' } }))
  await resend().trigger('click'); await flushPromises()
  expect(wrapper.get('[role="alert"]').text()).toBe(i18n.global.t('account.recoverLimited'))
  expect(wrapper.get('#recovery-wait').text()).toContain('7 segundos')
  expect(wrapper.find('.app-toast').exists()).toBe(false)
  await vi.advanceTimersByTimeAsync(7000)
  network.mockRejectedValueOnce(new TypeError('offline'))
  await resend().trigger('click'); await flushPromises()
  expect(wrapper.get('[role="alert"]').text()).toBe(i18n.global.t('errors.connection'))
  expect(wrapper.find('.app-toast').exists()).toBe(false)
})
it.each([
  [0, 'errors.connection'], [400, 'account.requestError'], [429, 'account.recoverLimited'], [500, 'errors.connection'],
] as const)('recovery reports the correct error for status %s', async (status, message) => {
  if (status === 0) network.mockRejectedValue(new DOMException('timeout', 'AbortError'))
  else network.mockResolvedValue(response({}, status))
  const { wrapper } = await account('recover'); await wrapper.get('input').setValue('test@example.com')
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(wrapper.find('.account-result').exists()).toBe(false)
  expect(wrapper.get('[role="alert"]').text()).toBe(i18n.global.t(message))
})
it('reset rejects mismatched passwords and removes the URL fragment', async () => {
  const { wrapper, router } = await account('reset', '#token=' + token); await passwords(wrapper, password, 'different password here')
  await wrapper.get('form').trigger('submit'); expect(network).not.toHaveBeenCalled(); expect(router.currentRoute.value.hash).toBe(''); expect(wrapper.text()).toContain(i18n.global.t('account.mismatch'))
})
it('reset sends exact fields and offers login without an automatic session', async () => {
  network.mockResolvedValue(response()); const { wrapper, pinia } = await account('reset', '#token=' + token); await passwords(wrapper)
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(network.mock.calls[0]![0]).toContain('/api/v1/usuarios/contrasena/recuperacion/restablecer')
  expect(JSON.parse(network.mock.calls[0]![1].body)).toEqual({ token, nuevaContrasena: password })
  expect(wrapper.text()).toContain(i18n.global.t('account.resetSuccess')); expect(wrapper.get('a[href="/login"]').attributes('href')).toBe('/login'); expect(useAuthStore(pinia).authenticated).toBe(false)
})
it('reset without a valid token never calls the backend', async () => {
  const { wrapper } = await account('reset'); await passwords(wrapper); await wrapper.get('form').trigger('submit'); expect(network).not.toHaveBeenCalled(); expect(wrapper.text()).toContain(i18n.global.t('account.tokenInvalid'))
})
it('keeps new auth routes public, redirects guests-only routes and supports email aliases', async () => {
  const pinia = createPinia(); const auth = useAuthStore(pinia)
  const router = createRouter({ history: createMemoryHistory(), routes: appRouter.options.routes }); router.beforeEach(sessionGuard(auth))
  for (const path of ['/registro', '/recuperar-contrasena', '/verificar-correo', '/restablecer-contrasena.html', '/verificar-correo.html']) { await router.push(path); expect(router.currentRoute.value.path).toBe(path) }
  auth.user = { idUsuario: 1, correo: 'test@example.com', rol: 'USUARIO' }; auth.accessToken = 'test'
  for (const path of ['/login', '/registro', '/recuperar-contrasena']) { await router.push(path); expect(router.currentRoute.value.path).toBe('/app') }
  await router.push('/restablecer-contrasena'); expect(router.currentRoute.value.path).toBe('/restablecer-contrasena')
})

it('redirects guests and members away from the administrative route', async () => {
  const pinia = createPinia(), auth = useAuthStore(pinia)
  const router = createRouter({ history: createMemoryHistory(), routes: appRouter.options.routes })
  router.beforeEach(sessionGuard(auth))
  await router.push('/admin?seccion=usuarios')
  expect(router.currentRoute.value.path).toBe('/login')
  auth.user = { idUsuario: 1, correo: 'test@example.com', rol: 'USUARIO' }; auth.accessToken = 'test'
  await router.push('/admin?seccion=usuarios')
  expect(router.currentRoute.value.path).toBe('/app')
  auth.user.rol = 'ADMINISTRADOR'
  await router.push('/admin?seccion=usuarios')
  expect(router.currentRoute.value.path).toBe('/admin')
  await router.push('/app/rutinas')
  expect(router.currentRoute.value.path).toBe('/admin')
})

function nativeDialog(wrapper: VueWrapper) {
  const dialog = wrapper.get<HTMLDialogElement>('dialog')
  Object.assign(dialog.element, {
    showModal() { dialog.element.open = true },
    close() { dialog.element.open = false },
  })
  return dialog
}

it('searches and paginates admin users and reports failed state changes without success', async () => {
  i18n.global.locale.value = 'en'
  vi.useFakeTimers()
  const ctx = await context('/admin?seccion=usuarios')
  const auth = useAuthStore(ctx.pinia)
  auth.user = { idUsuario: 1, correo: 'admin@example.com', rol: 'ADMINISTRADOR' }; auth.accessToken = 'test'
  const user = { id: 2, nombre: 'Alex', correo: 'alex@example.com', rol: 'USUARIO', estado: 'ACTIVO', correoVerificado: true, fechaRegistro: '2026-11-01T12:00:00Z' }
  let finishOld!: (result: Response) => void
  network.mockImplementation(async (url, init) => {
    if (init?.method === 'PATCH') return response({}, 500)
    const query = new URL(url).searchParams.get('buscar')
    if (query === 'old') return new Promise<Response>(resolve => { finishOld = resolve })
    if (query === 'absent') return response({ usuarios: [], hayMas: false, total: 0 })
    return response({ usuarios: [user], hayMas: true, total: 21 })
  })
  const wrapper = mount(AdminView, { global: ctx.global }); wrappers.push(wrapper); await flushPromises()
  const button = (text: string) => wrapper.findAll('button').find(item => item.text() === text)!
  const dialog = nativeDialog(wrapper)
  const search = wrapper.get('#admin-search')
  await search.setValue('old'); await vi.advanceTimersByTimeAsync(275)
  await search.setValue('Alex'); await vi.advanceTimersByTimeAsync(275); await flushPromises()
  finishOld(response({ usuarios: [], hayMas: false, total: 0 })); await flushPromises()
  expect(wrapper.get('.admin-results').text()).toContain('Alex')
  await button('Next').trigger('click'); await flushPromises()
  expect(network.mock.lastCall![0]).toContain('buscar=Alex&pagina=1')
  await button('Suspend account').trigger('click')
  await dialog.get('.secondary').trigger('click')
  expect(network.mock.calls.some(([, init]) => init.method === 'PATCH')).toBe(false)
  await button('Suspend account').trigger('click')
  await dialog.get('.primary').trigger('click'); await flushPromises()
  expect(dialog.element.open).toBe(true)
  expect(dialog.get('[role="alert"]').text()).toBe(i18n.global.t('admin.changeError'))
  expect(wrapper.find('.app-toast').exists()).toBe(false)
  await dialog.get('.secondary').trigger('click')
  await search.setValue('absent'); await vi.advanceTimersByTimeAsync(275); await flushPromises()
  expect(wrapper.text()).toContain('No users found with those details')
  await button('Clear').trigger('click'); await flushPromises()
  expect(network.mock.lastCall![0]).toContain('buscar=&pagina=0')
  expect(wrapper.get('.admin-results').text()).toContain('Alex')
})

it('offers support after throttling and submits only support fields', async () => {
  const ctx = await context('/login')
  network.mockResolvedValueOnce(response({}, 429)).mockResolvedValueOnce(new Response(null, { status: 204 }))
  const wrapper = mount(LoginView, { global: ctx.global }); wrappers.push(wrapper); await flushPromises()
  const dialog = nativeDialog(wrapper)
  await wrapper.get('#correo').setValue('help@example.com')
  await wrapper.get('#contrasena').setValue('private password')
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(wrapper.get('#auth-error').text()).toBe(i18n.global.t('support.loginLimited'))
  await wrapper.get('button[aria-haspopup="dialog"]').trigger('click')
  await dialog.get('textarea').setValue('No puedo acceder.')
  await dialog.get('form').trigger('submit'); await flushPromises()
  expect(network.mock.lastCall![0]).toContain('/api/v1/ayuda')
  expect(JSON.parse(network.mock.lastCall![1].body)).toEqual({ correo: 'help@example.com', descripcion: 'No puedo acceder.' })
  expect(wrapper.get('.app-toast').text()).toBe(i18n.global.t('support.sent'))
})

it('displays support messages and notes as text and separates empty results from errors', async () => {
  const ctx = await context('/admin?seccion=ayuda')
  const auth = useAuthStore(ctx.pinia)
  auth.user = { idUsuario: 1, correo: 'admin@example.com', rol: 'ADMINISTRADOR' }; auth.accessToken = 'test'
  const ticket = { id: 12, correo: 'qa@example.com', descripcion: '<img src=x onerror=alert(1)>', fecha: '2026-11-26T06:00:00Z', estado: 'PENDIENTE' }
  let fail = true
  let notes: unknown[] = []
  network.mockImplementation(async (url: string, init?: RequestInit) => {
    const path = new URL(url)
    if (path.pathname.endsWith('/no-leidas')) return response({ noLeidas: 0 })
    if (path.pathname.endsWith('/notas')) {
      notes = [{ id: 1, administrador: 1, fecha: ticket.fecha, nota: JSON.parse(init!.body as string).nota }]
      return new Response(null, { status: 204 })
    }
    if (path.pathname.endsWith('/12')) return response({ solicitud: ticket, historial: notes })
    if (fail) return response({}, 500)
    return response({ solicitudes: path.searchParams.get('estado') ? [] : [ticket], conteos: { pendientes: 1, enRevision: 0, resueltas: 0 }, hayMas: false })
  })
  const wrapper = mount(AdminView, { global: ctx.global }); wrappers.push(wrapper); await flushPromises()
  expect(wrapper.get('[role="alert"]').text()).toBe('No pudimos cargar las solicitudes.')
  fail = false
  await wrapper.findAll('button').find(button => button.text() === i18n.global.t('ex.retry'))!.trigger('click')
  await flushPromises()
  await wrapper.get('#help-state').setValue('RESUELTA'); await flushPromises()
  expect(wrapper.text()).toContain('No encontramos solicitudes.')
  await wrapper.get('#help-state').setValue(''); await flushPromises()
  await wrapper.get('.help-list button').trigger('click'); await flushPromises()
  expect(wrapper.get('.help-message').text()).toBe(ticket.descripcion)
  expect(wrapper.find('.help-message img').exists()).toBe(false)
  await wrapper.get('#help-internal-note').setValue('<b>Nota privada</b>')
  await wrapper.get('form:has(#help-internal-note)').trigger('submit'); await flushPromises()
  expect(wrapper.findAll('.help-message').at(-1)?.text()).toBe('<b>Nota privada</b>')
  expect(wrapper.find('.help-message b').exists()).toBe(false)
})

it('refreshes system status and distinguishes missing checks from a server connection error', async () => {
  const ctx = await context('/admin?seccion=sistema')
  const auth = useAuthStore(ctx.pinia)
  auth.user = { idUsuario: 1, correo: 'admin@example.com', rol: 'ADMINISTRADOR' }; auth.accessToken = 'test'
  const ok = { estado: 'OPERATIVO', motivo: 'RESPUESTA' }
  network.mockImplementation(async (url: string) => new URL(url).pathname.endsWith('/admin/estado')
    ? response({ backend: ok, baseDatos: ok, comprobadoEn: '2026-11-26T07:00:00Z' }) : response({ noLeidas: 0 }))
  const wrapper = mount(AdminView, { global: ctx.global }); wrappers.push(wrapper); await flushPromises()
  const states = () => wrapper.findAll('.status-card strong').map(card => card.attributes('data-state'))
  expect(states()).toEqual(['OPERATIVO', 'OPERATIVO', 'OPERATIVO', 'SIN_VERIFICAR'])
  network.mockRejectedValueOnce(new TypeError('offline'))
  await wrapper.findAll('button').find(button => button.text() === 'Actualizar estado')!.trigger('click')
  await flushPromises()
  expect(states()).toEqual(['OPERATIVO', 'PROBLEMAS', 'SIN_VERIFICAR', 'SIN_VERIFICAR'])
  expect(wrapper.text()).toContain('Última comprobación')
})

const emptyOverview = {
  usuarios: 17, activos30: 2, entrenamientos: 0, propuestas: 0, rutinasManuales: 0, rutinasIa: 0,
  desde: '2026-06-01', hasta: '2026-11-26', serie: [],
}

it('loads administrative statistics, retries a failed period and shows genuine empty activity', async () => {
  const ctx = await context('/admin')
  const auth = useAuthStore(ctx.pinia)
  auth.user = { idUsuario: 1, correo: 'admin@example.com', rol: 'ADMINISTRADOR' }; auth.accessToken = 'test'
  let fail = true
  network.mockImplementation(async (url: string) => {
    const parsed = new URL(url)
    if (!parsed.pathname.endsWith('/admin/dashboard')) return response({ noLeidas: 0 })
    return parsed.searchParams.get('periodo') === '30d' && fail ? response({}, 500) : response(emptyOverview)
  })
  const wrapper = mount(AdminView, { global: ctx.global }); wrappers.push(wrapper); await flushPromises()
  expect(wrapper.findAll('.overview-card strong').map(card => card.text())).toEqual(['17', '2', '0', '0'])
  expect(wrapper.text()).toContain('Sin actividad registrada en este período.')
  await wrapper.get('#admin-period').setValue('30d'); await flushPromises()
  expect(wrapper.get('[role="alert"]').text()).toContain('No pudimos cargar las estadísticas')
  expect(wrapper.find('.overview-card').exists()).toBe(false)
  fail = false
  await wrapper.get('.admin-dashboard button').trigger('click'); await flushPromises()
  expect(wrapper.findAll('.overview-card')).toHaveLength(4)
  expect(network.mock.lastCall![0]).toContain('periodo=30d')
})

it('groups the complete catalog and searches without paging', async () => {
  const ctx = await context('/admin?seccion=catalogo')
  const auth = useAuthStore(ctx.pinia)
  auth.user = { idUsuario: 1, correo: 'admin@example.com', rol: 'ADMINISTRADOR' }; auth.accessToken = 'test'
  const chest = { id: 1, codigo: 'PECHO', nombre: 'Pecho' }
  const back = { id: 2, codigo: 'ESPALDA', nombre: 'Espalda' }
  const catalogCalls = () => network.mock.calls.filter(([url]) => new URL(url).pathname === '/api/v1/admin/ejercicios')
  network.mockImplementation(async (url: string) => {
    if (new URL(url).pathname.endsWith('/no-leidas')) return response({ noLeidas: 0 })
    if (new URL(url).pathname.endsWith('/admin/dashboard')) return response(emptyOverview)
    expect(new URL(url).searchParams.has('texto')).toBe(false)
    return response([
      { id: 1, nombre: 'Z press', nombreAlternativo: 'Curl de bíceps', principales: [chest, back] },
      { id: 2, nombre: 'A press', principales: [chest] },
      { id: 3, nombre: 'Sin grupo', principales: [] },
    ])
  })
  const wrapper = mount(AdminView, { global: ctx.global }); wrappers.push(wrapper); await flushPromises()
  expect(wrapper.get('footer').text()).toContain('FitTrack')
  const groups = wrapper.findAll('details')
  expect(groups).toHaveLength(3)
  const chestGroup = groups.find(group => group.get('summary').text().includes('Pecho'))!
  expect(chestGroup.get('summary').text()).toContain('2 ejercicios')
  expect(chestGroup.findAll('li > span').map(row => row.text())).toEqual(['A press', 'Z press'])
  expect(groups.filter(group => group.text().includes('Z press'))).toHaveLength(2)
  expect(groups.at(-1)?.text()).toContain('Sin músculo principal')
  await wrapper.get('#catalog-search').setValue('BICEPS')
  const url = new URL(catalogCalls()[0]![0])
  expect(url.pathname).toBe('/api/v1/admin/ejercicios')
  expect(Object.fromEntries(url.searchParams)).toEqual({ idioma: 'es' })
  expect(wrapper.findAll('button').some(button => button.text() === 'Siguiente')).toBe(false)
  expect(wrapper.findAll('.catalog-exercises li > span').map(item => item.text())).toEqual(['Z press', 'Z press'])
  expect(wrapper.findAll('details').every(item => item.attributes('open') !== undefined)).toBe(true)
  await wrapper.get('#catalog-search').setValue('no existe')
  expect(wrapper.text()).toContain('No encontramos ejercicios con ese nombre')
  await wrapper.get('.catalog-clear').trigger('click')
  expect(wrapper.findAll('details')).toHaveLength(3)
  expect(catalogCalls()).toHaveLength(1)
  await ctx.router.push('/admin'); await flushPromises()
  expect(wrapper.get('footer').text()).toContain('FitTrack')
})

for (const mode of ['register', 'reset'] as const) {
  for (const [requirement, candidate] of Object.entries({
    length: 'Aa1!', uppercase: 'minusculas12345!', lowercase: 'MAYUSCULAS12345!',
    number: 'SinNumerosLargos!', special: 'SinEspecial12345',
  })) {
    it(`${mode} rejects missing ${requirement} and explains the requirement`, async () => {
      const { wrapper } = await account(mode, mode === 'reset' ? '#token=' + token : '')
      if (mode === 'register') await wrapper.get('input[type="email"]').setValue('test@example.com')
      await passwords(wrapper, candidate)
      expect(passwordRequirements(candidate)[requirement as keyof ReturnType<typeof passwordRequirements>]).toBe(false)
      await wrapper.get('form').trigger('submit')
      expect(network).not.toHaveBeenCalled()
      expect(wrapper.get('[role="alert"]').text()).toBe(i18n.global.t(`account.missing.${requirement}`))
      expect(wrapper.get('.password-requirements').findAll('li')).toHaveLength(5)
    })
  }
}
for (const mode of ['register', 'reset'] as const) {
  it(`${mode} shows only the dynamic requirements in ES/EN`, async () => {
    const { wrapper } = await account(mode, mode === 'reset' ? '#token=' + token : '')
    for (const locale of ['es', 'en'] as const) {
      i18n.global.locale.value = locale; await flushPromises()
      const policy = wrapper.get('#password-policy')
      expect(policy.find('p').exists()).toBe(false)
      expect(policy.findAll('li')).toHaveLength(5)
      expect(policy.text()).not.toMatch(/unicode|nfc|regex|normaliz/i)
      for (const requirement of ['length', 'uppercase', 'lowercase', 'number', 'special']) {
        expect(policy.text()).toContain(i18n.global.t(`account.requirements.${requirement}`))
        expect(i18n.global.te(`account.missing.${requirement}`, locale)).toBe(true)
      }
      await passwords(wrapper, '')
      expect(policy.findAll('.satisfied')).toHaveLength(0)
      await passwords(wrapper)
      expect(policy.findAll('.satisfied')).toHaveLength(5)
    }
  })
}

it('shows and updates only the authenticated admin profile', async () => {
  i18n.global.locale.value = 'es'
  const ctx = await context('/admin?seccion=perfil')
  const auth = useAuthStore(ctx.pinia)
  auth.user = { idUsuario: 1, correo: 'admin@example.test', rol: 'ADMINISTRADOR' }
  auth.accessToken = 'test'
  network.mockImplementation(async (url, init) => {
    expect(new URL(url).pathname).toBe('/api/v1/admin/perfil')
    if (init?.method === 'PUT') {
      expect(JSON.parse(String(init.body))).toEqual({ nombre: 'Nuevo nombre', apellidos: '', correo: 'admin@example.test' })
      return response({ nombre: 'Nuevo nombre', correo: 'admin@example.test', correoPendiente: false })
    }
    return response({ nombre: 'Nombre de prueba', correo: 'admin@example.test', correoPendiente: false })
  })
  const wrapper = mount(AdminView, { global: ctx.global }); wrappers.push(wrapper); await flushPromises()
  expect(wrapper.findAll('.admin-nav a').map(item => new URL(item.attributes('href')!, 'https://example.test').searchParams.get('seccion')))
    .toEqual([null, 'usuarios', 'perfil', 'catalogo', 'ayuda', 'sistema', 'actividad', 'retroalimentacion'])
  expect(wrapper.text()).not.toContain('Gestionar administradores')
  expect((wrapper.get('#admin-profile-name').element as HTMLInputElement).value).toBe('Nombre de prueba')
  await wrapper.get('#admin-profile-name').setValue('Nuevo nombre')
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(wrapper.text()).toContain('Cambios guardados.')
  await wrapper.get('#admin-profile-email').setValue('new@example.test')
  expect(wrapper.find('#admin-profile-password').exists()).toBe(true)
})

it('filters and pages the activity log', async () => {
  i18n.global.locale.value = 'es'
  const ctx = await context('/admin?seccion=actividad')
  const auth = useAuthStore(ctx.pinia)
  auth.user = { idUsuario: 1, correo: 'admin@example.test', rol: 'ADMINISTRADOR' }
  auth.accessToken = 'test'
  network.mockImplementation(async (url) => {
    const request = new URL(url)
    expect(request.pathname).toBe('/api/v1/admin/actividad')
    if (request.searchParams.get('pagina') === '1') return response({ eventos: [], hayMas: false })
    return response({
      eventos: [{ id: 'ACT-1', fecha: '2026-12-08T21:00:00Z', usuarioNombre: 'Ángela Núñez', categoria: 'IA', accion: 'GENERAR_RUTINA', resultado: 'CORRECTO' }],
      hayMas: true,
    })
  })
  const wrapper = mount(AdminView, { global: ctx.global }); wrappers.push(wrapper); await flushPromises()
  expect(wrapper.text()).toContain('Generar rutina')
  expect(wrapper.text()).toContain('Ángela Núñez')
  expect(wrapper.text()).not.toContain('#8')
  expect(wrapper.text()).toContain('Nombre, usuario o correo')
  await wrapper.get('input').setValue('nunez')
  await wrapper.get('select').setValue('IA')
  await wrapper.get('form').trigger('submit'); await flushPromises()
  expect(new URL(network.mock.lastCall![0]).searchParams.get('categoria')).toBe('IA')
  expect(new URL(network.mock.lastCall![0]).searchParams.get('usuario')).toBe('nunez')
  await wrapper.get('.pagination button:last-child').trigger('click'); await flushPromises()
  expect(new URL(network.mock.lastCall![0]).searchParams.get('pagina')).toBe('1')
  expect(wrapper.text()).toContain('No hay eventos para estos filtros.')
})
