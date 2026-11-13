import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import AppLayout from '../layouts/AppLayout.vue'
import App from '../App.vue'
import { router as appRouter } from '../router'
import { i18n } from '../i18n'
import { useAuthStore } from '../stores/auth'
import { navigationSection } from '../router/navigation'
let view: VueWrapper | undefined
beforeEach(() => {
  setActivePinia(createPinia()); i18n.global.locale.value = 'es'
  vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify({ noLeidas: 0 }))))
})
afterEach(() => { view?.unmount(); vi.restoreAllMocks() })
const cases = [
  ['/app', '/app'], ['/app/rutinas', '/app/rutinas'], ['/app/rutinas/nueva', '/app/rutinas'],
  ['/app/ejercicios/4', '/app/ejercicios'], ['/app/entrenar', '/app/entrenar'],
  ['/app/entrenar/123', '/app/entrenar'], ['/app/entrenamientos/123/completar', '/app/entrenar'],
  ['/app/entrenamientos/123/pendiente', '/app/entrenar'], ['/app/entrenamientos/123/resumen', '/app/entrenar'],
  ['/app/progreso', '/app/progreso'], ['/app/progreso/sesiones/123', '/app/progreso'],
  ['/app/notificaciones', '/app/notificaciones'], ['/app/perfil', '/app/perfil'],
] as const
async function shell(path: string) {
  const auth = useAuthStore(); auth.user = { idUsuario: 1, correo: 'one@example.test', rol: 'USUARIO' }; auth.accessToken = 'TEST'
  const router = createRouter({ history: createMemoryHistory(), routes: [
    { path: '/app/:pathMatch(.*)*', component: AppLayout }, { path: '/app', component: AppLayout },
    { path: '/login', component: { template: '<main>Login</main>' } },
  ] })
  await router.push(path); await router.isReady()
  view = mount({ template: '<RouterView />' }, { global: { plugins: [router, i18n] } }); await flushPromises()
  return { router, auth }
}
it.each(cases)('keeps one deterministic active destination for %s', async (path, expected) => {
  const { auth } = await shell(`${path}?origen=otra-cuenta`)
  expect(view!.find('.app-sidebar .sidebar-brand').exists()).toBe(true)
  expect(view!.findAll('.app-links a')).toHaveLength(7)
  const active = () => view!.findAll('.app-links a[aria-current=page]')
  expect(active()).toHaveLength(1); expect(active()[0]!.attributes('href')).toBe(expected)
  expect(active()[0]!.classes()).toContain('active'); expect(active()[0]!.find('svg').exists()).toBe(true)
  auth.user = { idUsuario: 2, correo: 'two@example.test', rol: 'USUARIO' }; await flushPromises()
  expect(active()).toHaveLength(1); expect(active()[0]!.attributes('href')).toBe(expected)
})
it('updates by link navigation and direct URL without stale account state', async () => {
  const { router } = await shell('/app/entrenar')
  await view!.get('.app-links a[href="/app/progreso"]').trigger('click'); await flushPromises()
  expect(view!.get('.app-links .active').attributes('href')).toBe('/app/progreso')
  await router.push('/app/entrenar?reload=1'); await flushPromises()
  expect(view!.get('.app-links .active').attributes('href')).toBe('/app/entrenar')
})
it('has no sidebar on a public route', async () => {
  await shell('/login'); expect(view!.find('.app-sidebar').exists()).toBe(false)
})
it('omits the topbar only on login and keeps the login hero brand', async () => {
  const pinia = createPinia()
  const auth = useAuthStore(pinia)
  auth.initialized = true
  const router = createRouter({ history: createMemoryHistory(), routes: appRouter.getRoutes() })
  await router.push('/login?source=test')
  view = mount(App, { global: { plugins: [pinia, router, i18n] } })
  expect(view.find('.topbar').exists()).toBe(false)
  expect(view.find('.login-page .hero-brand').exists()).toBe(true)
  await router.push('/registro')
  expect(view.find('.topbar .brand').exists()).toBe(true)
})
it('matches section boundaries and trailing slashes only', () => {
  expect(navigationSection('/app/entrenar/')).toBe('/app/entrenar')
  expect(navigationSection('/app/entrenar-otra')).toBeUndefined()
})
