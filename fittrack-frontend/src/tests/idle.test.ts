import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import { idleSettings, useIdleStore } from '../stores/idle'
import { useAuthStore } from '../stores/auth'
import { useProfileStore } from '../stores/profile'
import { useToastStore } from '../stores/toast'
import SessionIdle from '../components/auth/SessionIdle.vue'
import LoginView from '../views/LoginView.vue'
import { sessionGuard } from '../router'
import { i18n } from '../i18n'

const minute = 60000
const user = { idUsuario: 7, correo: 'idle@example.test', rol: 'USUARIO' }
const activityKey = 'fittrack.idle.activity.7'
const logoutKey = 'fittrack.idle.logout.7'
let wrapper: VueWrapper | undefined
beforeEach(() => {
  setActivePinia(createPinia())
  vi.stubEnv('VITE_SESSION_IDLE_TIMEOUT_MINUTES', '30')
  vi.stubEnv('VITE_SESSION_IDLE_WARNING_MINUTES', '2')
  vi.useFakeTimers({ toFake: ['Date', 'setTimeout', 'clearTimeout'] })
  vi.setSystemTime(new Date('2026-11-10T12:00:00Z'))
  i18n.global.locale.value = 'es'
})
afterEach(() => {
  wrapper?.unmount(); wrapper = undefined
  useIdleStore().stop(true); useToastStore().clear()
  vi.clearAllTimers(); vi.useRealTimers(); vi.restoreAllMocks(); vi.unstubAllEnvs()
})
function monitor() {
  const idle = useIdleStore(); const expire = vi.fn()
  idle.start(7, expire)
  return { idle, expire }
}
function storage(key: string, value: number) {
  localStorage.setItem(key, String(value))
  window.dispatchEvent(new StorageEvent('storage', { key, newValue: String(value), storageArea: localStorage }))
}
async function page(path = '/app/perfil', authenticated = true) {
  const auth = useAuthStore()
  await auth.bootstrap()
  if (authenticated) {
    auth.user = user; auth.accessToken = 'TEST-ACCESS'
    sessionStorage.setItem('fittrack.refresh', 'TEST-REFRESH')
  }
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(null, { status: 204 })))
  const router = createRouter({ history: createMemoryHistory(), routes: [
    { path: '/app/rutinas', meta: { requiresAuth: true }, component: { template: '<p>Routines</p>' } },
    { path: '/app/entrenar', meta: { requiresAuth: true }, component: { template: '<p>Train</p>' } },
    { path: '/app/progreso', meta: { requiresAuth: true }, component: { template: '<p>Progress</p>' } },
    { path: '/app/ejercicios', meta: { requiresAuth: true }, component: { template: '<p>Exercises</p>' } },
    { path: '/app/ejercicios/:id', meta: { requiresAuth: true }, component: { template: '<p>Exercise detail</p>' } },
    { path: '/app/perfil', meta: { requiresAuth: true }, component: { template: '<p>Profile</p>' } },
    { path: '/app', meta: { requiresAuth: true }, component: { template: '<p>Dashboard</p>' } },
    { path: '/login', name: 'login', component: LoginView },
    { path: '/registro', component: { template: '<p>Register</p>' } },
    { path: '/recuperar-contrasena', component: { template: '<p>Recovery</p>' } },
    { path: '/verificar-correo', component: { template: '<p>Verify</p>' } },
  ] })
  router.beforeEach(sessionGuard(auth))
  await router.push(path)
  wrapper = mount({ components: { SessionIdle }, template: '<RouterView /><SessionIdle />' }, { global: { plugins: [router, i18n] } })
  await flushPromises()
  return { auth, router, view: wrapper, idle: useIdleStore() }
}

it('uses configurable defaults and rejects invalid settings', () => {
  expect(idleSettings('', '')).toEqual({ timeoutMs: 30 * minute, warningMs: 2 * minute })
  expect(idleSettings('10', '1')).toEqual({ timeoutMs: 10 * minute, warningMs: minute })
  expect(idleSettings('-1', 'Infinity')).toEqual({ timeoutMs: 30 * minute, warningMs: 2 * minute })
  expect(idleSettings('1', '2')).toEqual({ timeoutMs: minute, warningMs: minute / 2 })
})
it('warns at 28 minutes and expires exactly once at 30', async () => {
  const { idle, expire } = monitor()
  await vi.advanceTimersByTimeAsync(28 * minute - 1)
  expect(idle.warning).toBe(false); expect(expire).not.toHaveBeenCalled()
  await vi.advanceTimersByTimeAsync(1); expect(idle.warning).toBe(true)
  await vi.advanceTimersByTimeAsync(2 * minute)
  expect(expire).toHaveBeenCalledTimes(1); expect(idle.timedOut).toBe(true)
  await vi.advanceTimersByTimeAsync(60 * minute); expect(expire).toHaveBeenCalledTimes(1)
})
it('real activity and continuing restart the deadline', async () => {
  const { idle, expire } = monitor()
  await vi.advanceTimersByTimeAsync(20 * minute); idle.recordActivity()
  await vi.advanceTimersByTimeAsync(28 * minute); expect(idle.warning).toBe(true)
  idle.recordActivity(); expect(idle.warning).toBe(false)
  await vi.advanceTimersByTimeAsync(29 * minute); expect(expire).not.toHaveBeenCalled()
  await vi.advanceTimersByTimeAsync(minute); expect(expire).toHaveBeenCalledTimes(1)
})
it('synthetic events do not count as user activity', async () => {
  const { expire } = monitor()
  await vi.advanceTimersByTimeAsync(29 * minute)
  for (const type of ['pointerdown', 'keydown', 'touchstart', 'scroll']) window.dispatchEvent(new Event(type))
  await vi.advanceTimersByTimeAsync(minute); expect(expire).toHaveBeenCalledTimes(1)
})
it('throttles writes and keeps one timer and one listener set', () => {
  const add = vi.spyOn(window, 'addEventListener'); const remove = vi.spyOn(window, 'removeEventListener')
  const set = vi.spyOn(Storage.prototype, 'setItem')
  const { idle } = monitor(); const count = add.mock.calls.length
  idle.start(7, vi.fn()); expect(add.mock.calls.length).toBe(count)
  set.mockClear()
  for (let index = 0; index < 1000; index++) idle.recordActivity()
  expect(set.mock.calls.length).toBeLessThanOrEqual(2); expect(vi.getTimerCount()).toBe(1)
  idle.stop(); expect(vi.getTimerCount()).toBe(0)
  expect(remove.mock.calls.filter(([type]) => ['pointerdown', 'keydown', 'touchstart', 'scroll'].includes(type))).toHaveLength(8)
})
it('checks wall time on focus after computer sleep', () => {
  const { expire } = monitor()
  vi.setSystemTime(Date.now() + 31 * minute)
  window.dispatchEvent(new Event('focus'))
  expect(expire).toHaveBeenCalledTimes(1)
})
it('shows warning on visibility return and expires on pageshow', () => {
  const { idle, expire } = monitor()
  vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('visible')
  vi.setSystemTime(Date.now() + 29 * minute)
  document.dispatchEvent(new Event('visibilitychange')); expect(idle.warning).toBe(true)
  vi.setSystemTime(Date.now() + 2 * minute)
  window.dispatchEvent(new Event('pageshow')); expect(expire).toHaveBeenCalledTimes(1)
})
it('does not revive an expired session through the first input after sleep', () => {
  const { idle, expire } = monitor()
  vi.setSystemTime(Date.now() + 31 * minute); idle.recordActivity()
  expect(expire).toHaveBeenCalledTimes(1)
})
it('restores a stale per-tab timestamp instead of resetting on reload', () => {
  sessionStorage.setItem(activityKey, String(Date.now() - 31 * minute))
  const { expire } = monitor(); expect(expire).toHaveBeenCalledTimes(1)
})
it('shares activity across tabs and isolates other accounts', async () => {
  const { idle, expire } = monitor()
  await vi.advanceTimersByTimeAsync(27 * minute)
  storage(activityKey, Date.now())
  await vi.advanceTimersByTimeAsync(28 * minute); expect(idle.warning).toBe(true)
  storage('fittrack.idle.activity.8', Date.now())
  await vi.advanceTimersByTimeAsync(2 * minute); expect(expire).toHaveBeenCalledTimes(1)
})
it('propagates idle logout even if activity follows in another tab', () => {
  const { expire } = monitor()
  vi.setSystemTime(Date.now() + minute)
  localStorage.setItem(logoutKey, String(Date.now()))
  localStorage.setItem(activityKey, String(Date.now()))
  window.dispatchEvent(new Event('focus'))
  expect(expire).toHaveBeenCalledTimes(1)
})
it('works locally when storage writes fail', async () => {
  vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => { throw new Error('Storage unavailable') })
  const { expire } = monitor()
  await vi.advanceTimersByTimeAsync(30 * minute); expect(expire).toHaveBeenCalledTimes(1)
})
it.each(['/login', '/registro', '/recuperar-contrasena', '/verificar-correo'])('public route %s does not run session timers', async path => {
  const { idle } = await page(path, false)
  expect(vi.getTimerCount()).toBe(0)
  await vi.advanceTimersByTimeAsync(40 * minute)
  expect(idle.timedOut).toBe(false)
})
it('warning action is labelled, keyboard accessible and continues the session', async () => {
  const { view, idle, auth } = await page()
  await vi.advanceTimersByTimeAsync(28 * minute)
  expect(view.get('.idle-warning').attributes('role')).toBe('alert')
  expect(view.get('.idle-warning button').element.tagName).toBe('BUTTON')
  await view.get('.idle-warning button').trigger('click')
  expect(idle.warning).toBe(false); expect(auth.authenticated).toBe(true)
  await vi.advanceTimersByTimeAsync(27 * minute); expect(idle.warning).toBe(false)
})
it.each(['es', 'en'] as const)('logout clears private state, replaces login and explains timeout in %s', async locale => {
  i18n.global.locale.value = locale
  const { auth, router, view } = await page()
  const profile = useProfileStore(); profile.deferred = true
  useToastStore().show('profile.savedToast')
  await vi.advanceTimersByTimeAsync(30 * minute); await flushPromises()
  expect(auth.authenticated).toBe(false); expect(auth.user).toBeNull(); expect(auth.accessToken).toBeNull()
  expect(profile.deferred).toBe(false); expect(profile.profile).toBeNull(); expect(useToastStore().message).toBe('')
  expect(sessionStorage.getItem('fittrack.refresh')).toBeNull()
  expect(router.currentRoute.value.path).toBe('/login')
  expect(view.text()).toContain(locale === 'es' ? 'Tu sesión se cerró por inactividad.' : 'Your session ended due to inactivity.')
  expect(auth.error).toBe('')
  expect(fetch).toHaveBeenCalledTimes(1)
  expect(JSON.parse(vi.mocked(fetch).mock.calls[0]![1]!.body as string)).toEqual({ refreshToken: 'TEST-REFRESH' })
  await router.push('/app'); expect(router.currentRoute.value.path).toBe('/login')
})
it('network failure cannot leave the user locally authenticated', async () => {
  const { auth, router, idle } = await page()
  vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('offline')))
  await vi.advanceTimersByTimeAsync(30 * minute); await flushPromises()
  expect(auth.authenticated).toBe(false); expect(idle.timedOut).toBe(true)
  expect(router.currentRoute.value.path).toBe('/login'); expect(auth.error).toBe('')
})
it('does not wait for a slow remote logout before clearing and navigating', async () => {
  const { auth, router, view } = await page()
  let finish!: (response: Response) => void
  vi.stubGlobal('fetch', vi.fn(() => new Promise<Response>(resolve => { finish = resolve })))
  await vi.advanceTimersByTimeAsync(30 * minute); await flushPromises()
  expect(auth.authenticated).toBe(false); expect(auth.loading).toBe(true)
  expect(router.currentRoute.value.path).toBe('/login')
  expect(view.text()).toContain('Tu sesión se cerró por inactividad.')
  finish(new Response(null, { status: 204 })); await flushPromises()
  expect(auth.loading).toBe(false)
})
it('manual logout stops the old timer and a new login starts clean', async () => {
  const { auth, idle, router } = await page()
  await vi.advanceTimersByTimeAsync(20 * minute); await auth.logout(); await flushPromises()
  await vi.advanceTimersByTimeAsync(40 * minute); expect(idle.timedOut).toBe(false)
  await router.push('/login')
  auth.accessToken = 'NEW-TEST'; auth.user = user
  await router.push('/app'); await flushPromises()
  expect(idle.timedOut).toBe(false)
  await vi.advanceTimersByTimeAsync(29 * minute); expect(auth.authenticated).toBe(true)
})
it('automatic refresh and API activity do not restart the idle deadline', async () => {
  const { auth } = await page()
  await vi.advanceTimersByTimeAsync(25 * minute)
  vi.stubGlobal('fetch', vi.fn().mockImplementation((url: string) => Promise.resolve(url.endsWith('/token/refresh')
    ? new Response(JSON.stringify({ accessToken: 'ROTATED', refreshToken: 'ROTATED-REFRESH', tipoToken: 'Bearer', usuario: user }), { status: 200 })
    : url.endsWith('/usuarios/me') ? new Response(JSON.stringify(user), { status: 200 }) : new Response(null, { status: 204 }))))
  await auth.refreshSession(); await auth.fetchCurrentUser()
  await vi.advanceTimersByTimeAsync(5 * minute); await flushPromises()
  expect(auth.authenticated).toBe(false)
})
it('unmount removes listeners and timers without losing the timestamp', async () => {
  await page(); expect(vi.getTimerCount()).toBe(1)
  wrapper!.unmount(); wrapper = undefined
  expect(vi.getTimerCount()).toBe(0); expect(sessionStorage.getItem(activityKey)).not.toBeNull()
})

it.each(['/app/ejercicios', '/app/ejercicios/5', '/app/rutinas', '/app/entrenar', '/app/progreso'])('expires idle session on exercise route %s', async path => {
  const { auth, router } = await page(path)
  await vi.advanceTimersByTimeAsync(30 * minute); await flushPromises()
  expect(auth.authenticated).toBe(false)
  expect(router.currentRoute.value.path).toBe('/login')
})
