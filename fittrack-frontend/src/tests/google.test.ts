import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia } from 'pinia'
import { mount, flushPromises, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import GoogleSignIn from '../components/auth/GoogleSignIn.vue'
import AccountView from '../views/AccountView.vue'
import LoginView from '../views/LoginView.vue'
import { useAuthStore } from '../stores/auth'
import { i18n } from '../i18n'
import type { GoogleCredential, GoogleIdentity } from '../types/google'
const session = { accessToken: 'access-test', refreshToken: 'refresh-test', tipoToken: 'Bearer', accessExpiresInSeconds: 900, usuario: { idUsuario: 1, correo: 'test@example.com', rol: 'USUARIO' } }
let callback: (response: GoogleCredential) => void
let clicked: () => void
let api: GoogleIdentity
const network = vi.fn()
const wrappers: VueWrapper[] = []
beforeEach(() => {
  vi.stubEnv('VITE_GOOGLE_CLIENT_ID', 'test-client.apps.googleusercontent.com')
  api = { initialize: vi.fn(config => { callback = config.callback }), renderButton: vi.fn((_element, options) => { clicked = options.click_listener }) }
  vi.stubGlobal('google', { accounts: { id: api } }); vi.stubGlobal('fetch', network); network.mockReset()
})
afterEach(() => { wrappers.splice(0).forEach(wrapper => wrapper.unmount()); vi.useRealTimers(); vi.unstubAllEnvs() })
async function render(screen: 'component' | 'register' | 'login' | 'link' = 'component') {
  const pinia = createPinia()
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/login', component: { template: '<div />' } }, { path: '/app', component: { template: '<div />' } }] }); await router.push('/login')
  const wrapper = screen === 'register'
    ? mount(AccountView, { props: { mode: 'register' }, global: { plugins: [pinia, router, i18n] } })
    : screen === 'login' ? mount(LoginView, { global: { plugins: [pinia, router, i18n] } })
      : mount(GoogleSignIn, { props: { linking: screen === 'link' }, global: { plugins: [pinia, router, i18n] } })
  wrappers.push(wrapper); await flushPromises()
  return { wrapper, router, auth: useAuthStore(pinia) }
}
function response(body: unknown, status = 200) { return new Response(JSON.stringify(body), { status }) }
it('links only after explicit confirmation, clears the password and preserves the session', async () => {
  const { wrapper, auth, router } = await render('link')
  auth.user = session.usuario
  auth.accessToken = session.accessToken
  network.mockResolvedValue(new Response(null, { status: 204 }))
  callback({ credential: 'ignored-token' })
  expect(network).not.toHaveBeenCalled()
  const input = wrapper.get('input[type="password"]')
  await input.setValue('test-password')
  clicked()
  callback({ credential: 'google-test-credential' }); await flushPromises()
  expect(network).toHaveBeenCalledTimes(1)
  const [url, options] = network.mock.calls[0]!
  expect(url).toContain('/api/v1/usuarios/google/vincular')
  expect(options.headers.get('Authorization')).toBe('Bearer access-test')
  expect(JSON.parse(options.body)).toEqual({ contrasena: 'test-password', idToken: 'google-test-credential' })
  expect((input.element as HTMLInputElement).value).toBe('')
  expect(wrapper.text()).toContain(i18n.global.t('google.linked'))
  expect(auth.user).toEqual(session.usuario)
  expect(router.currentRoute.value.path).toBe('/login')
})
it.each(['register', 'login'] as const)('Google works from the %s screen alongside the password form', async screen => {
  network.mockResolvedValueOnce(response(session)).mockResolvedValueOnce(response(session.usuario))
  const { wrapper, auth, router } = await render(screen)
  expect(wrapper.find('form input[type="email"]').exists()).toBe(true)
  expect(wrapper.find('form input[type="password"]').exists()).toBe(true)
  expect(wrapper.findComponent(GoogleSignIn).exists()).toBe(true)
  expect(api.initialize).toHaveBeenCalledWith(expect.not.objectContaining({ scope: expect.anything() }))
  callback({ credential: 'google-test-credential' }); await flushPromises()
  expect(auth.authenticated).toBe(true)
  expect(router.currentRoute.value.path).toBe('/app')
  expect(network).toHaveBeenCalledTimes(2)
})
it('explains account conflicts without linking or exposing server details', async () => {
  network.mockResolvedValue(response({ detail: 'private account detail' }, 409))
  const { wrapper, auth } = await render()
  callback({ credential: 'google-test-credential' }); await flushPromises()
  expect(wrapper.text()).toContain(i18n.global.t('google.conflict'))
  expect(wrapper.text()).not.toContain('private account detail')
  expect(auth.authenticated).toBe(false)
  expect(network).toHaveBeenCalledTimes(1)
})
it('missing Client ID does not load GIS or break local login', async () => {
  vi.stubEnv('VITE_GOOGLE_CLIENT_ID', ''); const { wrapper } = await render()
  expect(wrapper.get('button.google').attributes('disabled')).toBeDefined(); expect(wrapper.text()).toContain(i18n.global.t('google.unconfigured'))
  expect(api.initialize).not.toHaveBeenCalled(); expect(network).not.toHaveBeenCalled()
})
it('renders official GIS button, sends credential as idToken and uses the existing auth store', async () => {
  network.mockResolvedValueOnce(response(session)).mockResolvedValueOnce(response(session.usuario))
  const { wrapper, auth, router } = await render()
  expect(api.initialize).toHaveBeenCalledWith(expect.objectContaining({ client_id: 'test-client.apps.googleusercontent.com', ux_mode: 'popup', auto_select: false }))
  expect(api.renderButton).toHaveBeenCalled()
  callback({ credential: 'google-test-credential' }); await flushPromises()
  expect(network.mock.calls[0]![0]).toContain('/api/v1/usuarios/login/google')
  expect(JSON.parse(network.mock.calls[0]![1].body)).toEqual({ idToken: 'google-test-credential', dispositivo: 'FitTrack Web' })
  expect(network.mock.calls[1]![0]).toContain('/api/v1/usuarios/me')
  expect(auth.authenticated).toBe(true); expect(sessionStorage.getItem('fittrack.refresh')).toBe('refresh-test'); expect(localStorage.getItem('accessToken')).toBeNull(); expect(router.currentRoute.value.path).toBe('/app')
  expect(wrapper.text()).not.toContain('google-test-credential')
})
it('backend Google rejection clears credentials without showing backend internals', async () => {
  network.mockResolvedValue(response({ detail: 'cryptographic internals' }, 401)); const { wrapper, auth } = await render()
  callback({ credential: 'google-test-credential' }); await flushPromises()
  expect(auth.authenticated).toBe(false); expect(auth.accessToken).toBeNull(); expect(sessionStorage.length).toBe(0)
  expect(wrapper.text()).toContain(i18n.global.t('google.failed')); expect(wrapper.text()).not.toContain('cryptographic internals')
})
it('failed me after Google login also clears accepted credentials', async () => {
  network.mockResolvedValueOnce(response(session)).mockResolvedValueOnce(response({}, 500)); const { auth } = await render()
  callback({ credential: 'google-test-credential' }); await flushPromises()
  expect(auth.accessToken).toBeNull(); expect(auth.user).toBeNull(); expect(sessionStorage.length).toBe(0)
})
it('missing credential and incomplete popup are controlled and never call backend', async () => {
  const { wrapper } = await render(); callback({}); await flushPromises(); expect(wrapper.text()).toContain(i18n.global.t('google.failed')); expect(network).not.toHaveBeenCalled()
  vi.useFakeTimers(); clicked(); await vi.advanceTimersByTimeAsync(60000)
  expect(wrapper.text()).toContain(i18n.global.t('google.incomplete')); expect(network).not.toHaveBeenCalled()
})
it('library load failure is controlled and script uses the official URL', async () => {
  vi.stubGlobal('google', undefined)
  const { wrapper } = await render()
  const script = document.querySelector<HTMLScriptElement>('script[src="https://accounts.google.com/gsi/client"]')
  expect(script).not.toBeNull(); script!.dispatchEvent(new Event('error')); await flushPromises()
  expect(wrapper.text()).toContain(i18n.global.t('google.unavailable')); expect(network).not.toHaveBeenCalled()
})
it('re-renders localized button without reinitializing GIS and ignores callbacks after unmount', async () => {
  i18n.global.locale.value = 'es'; const { wrapper } = await render(); i18n.global.locale.value = 'en'; await flushPromises()
  expect(api.initialize).toHaveBeenCalledTimes(1); expect(api.renderButton).toHaveBeenLastCalledWith(expect.any(HTMLElement), expect.objectContaining({ locale: 'en' }))
  wrapper.unmount(); wrappers.splice(wrappers.indexOf(wrapper), 1); callback({ credential: 'late-credential' }); await flushPromises(); expect(network).not.toHaveBeenCalled()
})
