import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { createPinia } from 'pinia'
import { mount, flushPromises, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import AccountView from '../views/AccountView.vue'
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
it.each([
  [0, 'errors.connection'], [400, 'account.requestError'], [429, 'account.requestError'], [500, 'errors.connection'],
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
