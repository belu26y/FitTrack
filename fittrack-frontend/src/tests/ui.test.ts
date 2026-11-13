import { beforeEach, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter } from 'vue-router'
import { mount, flushPromises } from '@vue/test-utils'
import { useAuthStore } from '../stores/auth'
import { usePreferencesStore } from '../stores/preferences'
import { sessionGuard } from '../router'
import { i18n } from '../i18n'
import es from '../i18n/es.json'
import en from '../i18n/en.json'
import LoginView from '../views/LoginView.vue'
import PreferencesControls from '../components/common/PreferencesControls.vue'
beforeEach(() => setActivePinia(createPinia()))
it('protects app and redirects authenticated users away from login', async () => {
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/app', component: { template: '<div />' }, meta: { requiresAuth: true } }, { path: '/login', name: 'login', component: LoginView }] })
  const auth = useAuthStore(); router.beforeEach(sessionGuard(auth)); await router.push('/app'); expect(router.currentRoute.value.path).toBe('/login')
  auth.user = { idUsuario: 1, correo: 'test@example.com', rol: 'USUARIO' }; auth.accessToken = 'test'
  await router.push('/app'); await router.push('/login'); expect(router.currentRoute.value.path).toBe('/app')
})
it('switches themes and follows system changes', () => {
  let listener!: () => void
  const media = { matches: false, addEventListener: vi.fn((_event, callback) => { listener = callback }) }
  vi.stubGlobal('matchMedia', () => media)
  const preferences = usePreferencesStore()
  preferences.theme = 'dark'; expect(document.documentElement.dataset.theme).toBe('dark')
  preferences.theme = 'light'; expect(document.documentElement.dataset.theme).toBe('light')
  preferences.theme = 'system'; media.matches = true; listener(); expect(document.documentElement.dataset.theme).toBe('dark')
  expect(localStorage.getItem('fittrack.theme')).toBe('system')
})
it('has matching ES/EN translation keys and no empty translations', () => {
  function keys(value: object, prefix = ''): string[] { return Object.entries(value).flatMap(([key, entry]) => typeof entry === 'object' ? keys(entry, prefix + key + '.') : (expect(entry).toBeTruthy(), [prefix + key])) }
  expect(keys(es)).toEqual(keys(en))
  for (const locale of ['es', 'en'] as const) for (const key of keys(es)) expect(i18n.global.t(key, {}, { locale })).toBeTruthy()
  for (const locale of ['es', 'en'] as const) { expect(i18n.global.te('login.email', locale)).toBe(true); expect(i18n.global.te('dashboard.logout', locale)).toBe(true) }
})
it('renders labelled login fields, toggles password, validates without network', async () => {
  const network = vi.fn(); vi.stubGlobal('fetch', network)
  const router = createRouter({ history: createMemoryHistory(), routes: [{ path: '/login', component: LoginView }] })
  await router.push('/login')
  const wrapper = mount(LoginView, { global: { plugins: [createPinia(), i18n, router] } })
  expect(wrapper.find('label[for="correo"]').exists()).toBe(true)
  expect(wrapper.find('input[type="email"]').exists()).toBe(true)
  expect(wrapper.find('input[type="password"]').exists()).toBe(true)
  await wrapper.find('.password-field button').trigger('click'); expect(wrapper.find('#contrasena').attributes('type')).toBe('text')
  await wrapper.find('form').trigger('submit'); await flushPromises(); expect(wrapper.find('[role="alert"]').exists()).toBe(true); expect(network).not.toHaveBeenCalled()
  expect(wrapper.find('.google').attributes('disabled')).toBeDefined()
})

it('offers verification resend only after the login API identifies an unverified email', async () => {
  const reply = (status: number, detail: string) => new Response(JSON.stringify({ detail }), { status })
  const network = vi.fn()
    .mockResolvedValueOnce(reply(401, 'Credenciales inválidas.'))
    .mockResolvedValueOnce(reply(403, 'Cuenta no disponible.'))
    .mockResolvedValueOnce(reply(403, 'Debes verificar tu correo electrónico antes de iniciar sesión.'))
  vi.stubGlobal('fetch', network)
  const router = createRouter({ history: createMemoryHistory(), routes: [
    { path: '/login', component: LoginView },
    { path: '/registro', component: LoginView },
    { path: '/recuperar-contrasena', component: LoginView },
  ] })
  await router.push('/login')
  const wrapper = mount(LoginView, { global: { plugins: [createPinia(), i18n, router] } })
  try {
    expect(wrapper.find('.resend').exists()).toBe(false)
    expect(wrapper.findAll('.auth-links a').map(link => link.attributes('href'))).toEqual(['/registro', '/recuperar-contrasena'])
    expect(wrapper.get('.access-panel > .session-note').text()).toBe(i18n.global.t('login.sessionNote'))
    await wrapper.get('#correo').setValue('test@example.com')
    const submit = async () => {
      await wrapper.get('#contrasena').setValue('test-password')
      await wrapper.get('form').trigger('submit')
      await flushPromises()
    }
    for (const status of [401, 403]) {
      await submit()
      expect(wrapper.find('.resend').exists(), `HTTP ${status}`).toBe(false)
    }
    await submit()
    expect(wrapper.get('#auth-error').text()).toBe(i18n.global.t('errors.emailNotVerified'))
    expect((wrapper.get('.resend input').element as HTMLInputElement).value).toBe('test@example.com')
    await wrapper.get('#correo').setValue('other@example.com')
    expect(wrapper.find('.resend').exists()).toBe(false)
  } finally {
    wrapper.unmount()
  }
})

it('opens preferences, closes on Escape and restores focus, outside click and focus', async () => {
  const wrapper = mount(PreferencesControls, { attachTo: document.body, global: { plugins: [createPinia(), i18n] } })
  const trigger = wrapper.get('.preferences-trigger')
  expect(wrapper.find('select').exists()).toBe(false)
  expect(trigger.attributes('aria-expanded')).toBe('false')
  await trigger.trigger('click')
  expect(trigger.attributes('aria-expanded')).toBe('true')
  expect(wrapper.get('.preferences-popover').element.contains(document.activeElement)).toBe(true)
  document.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
  await flushPromises()
  expect(wrapper.find('.preferences-popover').exists()).toBe(false)
  expect(document.activeElement).toBe(trigger.element)
  await trigger.trigger('click')
  document.body.dispatchEvent(new Event('pointerdown', { bubbles: true }))
  await flushPromises()
  expect(wrapper.find('.preferences-popover').exists()).toBe(false)
  await trigger.trigger('click')
  document.body.dispatchEvent(new Event('focusin', { bubbles: true }))
  await flushPromises()
  expect(wrapper.find('.preferences-popover').exists()).toBe(false)
  await trigger.trigger('click'); await trigger.trigger('click')
  expect(wrapper.find('.preferences-popover').exists()).toBe(false)
  wrapper.unmount()
})
it('changes language and every theme from segmented preferences without submitting', async () => {
  i18n.global.locale.value = 'es'
  const pinia = createPinia()
  const wrapper = mount(PreferencesControls, { global: { plugins: [pinia, i18n] } })
  await wrapper.get('.preferences-trigger').trigger('click'); await flushPromises()
  const languages = wrapper.findAll('fieldset')[0]!.findAll('button')
  await languages[1]!.trigger('click')
  expect(i18n.global.locale.value).toBe('en')
  expect(wrapper.get('h3').text()).toBe('Preferences')
  expect(wrapper.findAll('fieldset')[0]!.findAll('button')[1]!.attributes('aria-pressed')).toBe('true')
  await wrapper.findAll('fieldset')[0]!.findAll('button')[0]!.trigger('click')
  expect(i18n.global.locale.value).toBe('es')
  expect(localStorage.getItem('fittrack.locale')).toBe('es')
  const themes = () => wrapper.findAll('fieldset')[1]!.findAll('button')
  for (const [index, theme] of ['light', 'dark', 'system'].entries()) {
    await themes()[index]!.trigger('click')
    expect(usePreferencesStore(pinia).theme).toBe(theme)
    expect(themes()[index]!.attributes('aria-pressed')).toBe('true')
    expect(themes().filter(button => button.attributes('aria-pressed') === 'true')).toHaveLength(1)
    expect(localStorage.getItem('fittrack.theme')).toBe(theme)
  }
  for (const button of wrapper.findAll('button')) expect(button.attributes('type')).toBe('button')
  expect(wrapper.emitted('submit')).toBeUndefined()
  wrapper.unmount()
})
