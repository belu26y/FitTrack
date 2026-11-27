import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useAuthStore } from '../stores/auth'
import { ApiError, request } from '../api/client'
const session = { accessToken: 'access-test', refreshToken: 'refresh-test', tipoToken: 'Bearer', accessExpiresInSeconds: 900, usuario: { idUsuario: 1, correo: 'test@example.com', rol: 'USUARIO' } }
function response(body: unknown, status = 200) { return new Response(status === 204 ? null : JSON.stringify(body), { status }) }
beforeEach(() => setActivePinia(createPinia()))
describe('auth', () => {
  it.each(['/api/v1/usuarios/login', '/api/v1/usuarios/login/google', '/api/v1/usuarios/token/refresh'])(
    'waits for a cold start without resending %s', async path => {
      vi.useFakeTimers()
      try {
        const network = vi.fn((_url, options: RequestInit) => new Promise<Response>((resolve, reject) => {
          options.signal?.addEventListener('abort', () => reject(new DOMException('Aborted', 'AbortError')), { once: true })
          setTimeout(() => resolve(response(session)), 47_000)
        }))
        vi.stubGlobal('fetch', network)
        const pending = expect(request(path, { method: 'POST' })).resolves.toEqual(session)
        await vi.advanceTimersByTimeAsync(47_000)
        await pending
        expect(network).toHaveBeenCalledTimes(1)
      } finally { vi.useRealTimers() }
    },
  )
  const jornada = '/api/v1/rutinas/propuestas-ia/jornada'
  function activeSession() {
    const auth = useAuthStore()
    auth.user = session.usuario; auth.accessToken = session.accessToken
    sessionStorage.setItem('fittrack.refresh', session.refreshToken)
    return auth
  }
  it.each([200, 400, 403, 404, 409, 422, 500, 503, 504, 0])('keeps IA session after status %s', async status => {
    const auth = activeSession(), network = vi.fn()
    if (status) network.mockResolvedValue(response({}, status))
    else network.mockRejectedValue(new DOMException('timeout', 'AbortError'))
    vi.stubGlobal('fetch', network)
    const pending = auth.authorized(jornada, { method: 'POST' })
    if (status === 200) await expect(pending).resolves.toEqual({})
    else await expect(pending).rejects.toMatchObject({ status, kind: status === 0 ? 'NETWORK_ERROR' : status >= 500 ? 'SERVER_ERROR' : 'BUSINESS_ERROR' })
    expect(auth.authenticated).toBe(true)
    expect(sessionStorage.getItem('fittrack.refresh')).toBe(session.refreshToken)
    expect(network).toHaveBeenCalledTimes(1)
    expect(new Headers(network.mock.calls[0]![1].headers).get('Authorization')).toBe('Bearer access-test')
    expect(localStorage.length).toBe(0)
  })
  it.each([401, 500, 0])('only signs out after confirmed refresh rejection (%s)', async status => {
    const auth = activeSession(), network = vi.fn().mockResolvedValueOnce(response({}, 401))
    if (status) network.mockResolvedValueOnce(response({}, status))
    else network.mockRejectedValueOnce(new TypeError('offline'))
    vi.stubGlobal('fetch', network)
    await expect(auth.authorized(jornada, { method: 'POST' })).rejects.toMatchObject({ status })
    expect(auth.authenticated).toBe(status !== 401)
    expect(sessionStorage.getItem('fittrack.refresh')).toBe(status === 401 ? null : session.refreshToken)
    expect(network).toHaveBeenCalledTimes(2)
    expect(network.mock.calls[1]![0]).toContain('/token/refresh')
  })
  it('retries the IA POST once with the rotated Bearer after a genuine 401', async () => {
    const auth = activeSession()
    const rotated = { ...session, accessToken: 'new-access', refreshToken: 'new-refresh' }
    const network = vi.fn().mockResolvedValueOnce(response({}, 401))
      .mockResolvedValueOnce(response(rotated)).mockResolvedValueOnce(response({ id: 42 }))
    vi.stubGlobal('fetch', network)
    const options = { method: 'POST', body: '{"objetivos":[1],"grupos":[2],"minutos":60}' }
    await expect(auth.authorized(jornada, options)).resolves.toEqual({ id: 42 })
    expect(network).toHaveBeenCalledTimes(3)
    expect(network.mock.calls[2]![1].body).toBe(options.body)
    expect(new Headers(network.mock.calls[2]![1].headers).get('Authorization')).toBe('Bearer new-access')
    expect(sessionStorage.getItem('fittrack.refresh')).toBe('new-refresh')
    expect(auth.authenticated).toBe(true)
  })
  it('starts unauthenticated with no session and makes no requests', async () => {
    const network = vi.fn(); vi.stubGlobal('fetch', network)
    const auth = useAuthStore(); await auth.bootstrap()
    expect(auth.authenticated).toBe(false); expect(auth.initialized).toBe(true); expect(network).not.toHaveBeenCalled()
  })
  it('restores and rotates refresh then loads me once for simultaneous bootstrap', async () => {
    sessionStorage.setItem('fittrack.refresh', 'old')
    const network = vi.fn().mockResolvedValueOnce(response(session)).mockResolvedValueOnce(response(session.usuario)); vi.stubGlobal('fetch', network)
    const auth = useAuthStore(); await Promise.all([auth.bootstrap(), auth.bootstrap()])
    expect(auth.authenticated).toBe(true); expect(sessionStorage.getItem('fittrack.refresh')).toBe('refresh-test'); expect(network).toHaveBeenCalledTimes(2)
    expect(new Headers(network.mock.calls[1]![1].headers).get('Authorization')).toBe('Bearer access-test')
    expect(localStorage.length).toBe(0)
  })
  it('clears credentials after refresh failure', async () => {
    sessionStorage.setItem('fittrack.refresh', 'old'); vi.stubGlobal('fetch', vi.fn().mockResolvedValue(response({}, 401)))
    const auth = useAuthStore(); await auth.bootstrap()
    expect(auth.authenticated).toBe(false); expect(auth.accessToken).toBeNull(); expect(sessionStorage.length).toBe(0)
  })
  it('login sends exact backend fields and updates state', async () => {
    const network = vi.fn().mockResolvedValueOnce(response(session)).mockResolvedValueOnce(response(session.usuario)); vi.stubGlobal('fetch', network)
    const auth = useAuthStore(); await auth.login({ correo: 'test@example.com', contrasena: 'example' })
    expect(auth.user).toEqual(session.usuario); expect(auth.authenticated).toBe(true)
    expect(JSON.parse(network.mock.calls[0]![1].body)).toEqual({ correo: 'test@example.com', contrasena: 'example' })
  })
  it('clears state even if backend logout fails', async () => {
    const auth = useAuthStore(); auth.user = session.usuario; auth.accessToken = 'access-test'; sessionStorage.setItem('fittrack.refresh', 'current')
    const network = vi.fn().mockRejectedValue(new TypeError('offline')); vi.stubGlobal('fetch', network)
    await auth.logout(); expect(auth.user).toBeNull(); expect(auth.accessToken).toBeNull(); expect(sessionStorage.length).toBe(0)
    expect(JSON.parse(network.mock.calls[0]![1].body)).toEqual({ refreshToken: 'current' })
  })
  it('shares rotation for concurrent 401 requests and retries once', async () => {
    const auth = useAuthStore(); auth.accessToken = 'old'; sessionStorage.setItem('fittrack.refresh', 'old-refresh')
    let rotations = 0
    const network = vi.fn(async (url: string, init: RequestInit) => {
      if (url.endsWith('/token/refresh')) { rotations++; return response(session) }
      return new Headers(init.headers).get('Authorization') === 'Bearer old' ? response({}, 401) : response(session.usuario)
    }); vi.stubGlobal('fetch', network)
    await Promise.all([auth.fetchCurrentUser(), auth.fetchCurrentUser()])
    expect(rotations).toBe(1); expect(auth.user).toEqual(session.usuario)
  })
  it('does not loop when retry also returns 401', async () => {
    const auth = useAuthStore(); auth.accessToken = 'old'; sessionStorage.setItem('fittrack.refresh', 'old-refresh')
    const network = vi.fn().mockResolvedValueOnce(response({}, 401)).mockResolvedValueOnce(response(session)).mockResolvedValueOnce(response({}, 401)); vi.stubGlobal('fetch', network)
    await expect(auth.fetchCurrentUser()).rejects.toBeInstanceOf(ApiError)
    expect(network).toHaveBeenCalledTimes(3); expect(auth.authenticated).toBe(false); expect(sessionStorage.length).toBe(0)
  })
  it('does not restore credentials from a late request after clearing session', async () => {
    sessionStorage.setItem('fittrack.refresh', 'old')
    let finish!: (value: Response) => void
    vi.stubGlobal('fetch', vi.fn(() => new Promise<Response>(resolve => { finish = resolve })))
    const auth = useAuthStore(); const pending = auth.refreshSession(); auth.clearSession(); finish(response(session)); await pending
    expect(auth.accessToken).toBeNull(); expect(sessionStorage.length).toBe(0)
  })
  it('clears immediately during rotation then revokes the rotated refresh without restoring credentials', async () => {
    const auth = useAuthStore(); auth.user = session.usuario; auth.accessToken = 'old'
    sessionStorage.setItem('fittrack.refresh', 'old-refresh')
    let finish!: (value: Response) => void
    const network = vi.fn().mockImplementationOnce(() => new Promise<Response>(resolve => { finish = resolve }))
      .mockResolvedValueOnce(response(null, 204))
    vi.stubGlobal('fetch', network)
    const rotation = auth.refreshSession(); const logout = auth.logout()
    expect(auth.authenticated).toBe(false); expect(sessionStorage.getItem('fittrack.refresh')).toBeNull()
    finish(response(session)); await rotation; await logout
    expect(auth.authenticated).toBe(false); expect(sessionStorage.getItem('fittrack.refresh')).toBeNull()
    expect(JSON.parse(network.mock.calls[1]![1].body)).toEqual({ refreshToken: 'refresh-test' })
  })
})
