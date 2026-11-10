import { afterEach, expect, it, vi } from 'vitest'
import { createPinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import { mount, flushPromises, type VueWrapper } from '@vue/test-utils'
import App from '../App.vue'
import VerifyEmailView from '../views/VerifyEmailView.vue'
import AccountView from '../views/AccountView.vue'
import NotFoundView from '../views/NotFoundView.vue'
import { router as appRouter, sessionGuard } from '../router'
import { useAuthStore } from '../stores/auth'
import { i18n } from '../i18n'
const wrappers: VueWrapper[] = []
afterEach(() => wrappers.splice(0).forEach(wrapper => wrapper.unmount()))
async function open(url: string) {
  const pinia = createPinia()
  const router = createRouter({ history: createMemoryHistory(), routes: appRouter.options.routes })
  router.beforeEach(sessionGuard(useAuthStore(pinia)))
  await router.push(url)
  const resolved = router.currentRoute.value.matched.at(-1)?.components?.default
  const originalHash = router.currentRoute.value.hash
  const wrapper = mount(App, { global: { plugins: [pinia, router, i18n] } })
  wrappers.push(wrapper)
  await flushPromises()
  return { router, wrapper, resolved, originalHash }
}
for (const path of ['/verificar-correo', '/verificar-correo.html#token=abc']) {
  it(`${path} resolves and renders the verification view, not 404`, async () => {
    const network = vi.fn(); vi.stubGlobal('fetch', network)
    const { router, wrapper, resolved } = await open(path)
    expect(resolved).toBe(VerifyEmailView)
    expect(wrapper.findComponent(VerifyEmailView).exists()).toBe(true)
    expect(wrapper.findComponent(NotFoundView).exists()).toBe(false)
    expect(router.currentRoute.value.hash).toBe('')
    expect(wrapper.text()).toContain(i18n.global.t('account.tokenInvalid'))
    expect(network).not.toHaveBeenCalled()
  })
}
for (const path of ['/restablecer-contrasena', '/restablecer-contrasena.html#token=abc']) {
  it(`${path} resolves and renders reset mode, not 404`, async () => {
    const network = vi.fn(); vi.stubGlobal('fetch', network)
    const { router, wrapper, resolved } = await open(path)
    expect(resolved).toBe(AccountView)
    expect(wrapper.findComponent(AccountView).props('mode')).toBe('reset')
    expect(wrapper.findComponent(NotFoundView).exists()).toBe(false)
    expect(wrapper.findAll('input[autocomplete="new-password"]')).toHaveLength(2)
    expect(router.currentRoute.value.hash).toBe('')
    expect(network).not.toHaveBeenCalled()
  })
}
it('a genuinely unknown route still renders 404', async () => {
  const { wrapper, resolved } = await open('/this-route-does-not-exist.html')
  expect(resolved).toBe(NotFoundView)
  expect(wrapper.findComponent(NotFoundView).exists()).toBe(true)
})
for (const path of ['/verificar-correo', '/verificar-correo.html']) {
  it(`${path} processes a valid-format fragment once through the real RouterView`, async () => {
    const token = 'A'.repeat(43)
    const network = vi.fn().mockResolvedValue(new Response(JSON.stringify({ mensaje: 'ok' }), { status: 200 }))
    vi.stubGlobal('fetch', network)
    const { wrapper, router, originalHash } = await open(`${path}#token=${token}`)
    expect(originalHash).toBe(`#token=${token}`)
    expect(wrapper.findComponent(VerifyEmailView).exists()).toBe(true)
    expect(network).toHaveBeenCalledTimes(1)
    expect(network.mock.calls[0]![0]).toContain('/api/v1/usuarios/verificar-correo')
    expect(JSON.parse(network.mock.calls[0]![1].body)).toEqual({ token })
    expect(router.currentRoute.value.hash).toBe('')
    expect(wrapper.text()).toContain(i18n.global.t('account.verifySuccess'))
  })
}
for (const path of ['/restablecer-contrasena', '/restablecer-contrasena.html']) {
  it(`${path} retains the fragment in memory for reset after cleaning the URL`, async () => {
    const token = 'A'.repeat(43)
    const network = vi.fn().mockResolvedValue(new Response(JSON.stringify({ mensaje: 'ok' }), { status: 200 }))
    vi.stubGlobal('fetch', network)
    const { wrapper, router } = await open(`${path}#token=${token}`)
    expect(router.currentRoute.value.hash).toBe('')
    const fields = wrapper.findAll('input[autocomplete="new-password"]')
    for (const field of fields) await field.setValue('UnaFraseDePrueba123!')
    await wrapper.get('form').trigger('submit'); await flushPromises()
    expect(network).toHaveBeenCalledTimes(1)
    expect(network.mock.calls[0]![0]).toContain('/api/v1/usuarios/contrasena/recuperacion/restablecer')
    expect(JSON.parse(network.mock.calls[0]![1].body)).toEqual({ token, nuevaContrasena: 'UnaFraseDePrueba123!' })
    expect(wrapper.text()).toContain(i18n.global.t('account.resetSuccess'))
  })
}
