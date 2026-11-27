export class ApiError extends Error {
  constructor(public status: number, public codigo?: string, public profileFields?: string[], public retryAfter?: number) { super('API request failed') }
  get kind() {
    return this.status === 0 ? 'NETWORK_ERROR' : this.status === 401 ? 'AUTH_ERROR'
      : this.status >= 500 ? 'SERVER_ERROR' : 'BUSINESS_ERROR'
  }
}
const base = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080').replace(/\/$/, '')
const coldStartPaths = new Set([
  '/api/v1/usuarios/login',
  '/api/v1/usuarios/login/google',
  '/api/v1/usuarios/token/refresh',
])
export async function request<T>(path: string, options: RequestInit = {}, token?: string): Promise<T> {
  const controller = new AbortController()
  const cancel = () => controller.abort()
  if (options.signal?.aborted) cancel()
  options.signal?.addEventListener('abort', cancel, { once: true })
  // El servicio de autenticación en Render Free puede arrancar bajo demanda.
  const timer = setTimeout(() => controller.abort(), coldStartPaths.has(path) ? 90_000 : 15_000)
  try {
    const headers = new Headers(options.headers)
    if (!headers.has('Accept')) headers.set('Accept', 'application/json')
    if (options.body && !(options.body instanceof FormData)) headers.set('Content-Type', 'application/json')
    if (token) headers.set('Authorization', `Bearer ${token}`)
    const response = await fetch(`${base}${path}`, { ...options, headers, signal: controller.signal, cache: 'no-store', credentials: 'omit' })
    if (!response.ok) {
      let codigo: string | undefined
      let profileFields: string[] | undefined
      try {
        const problem = await response.json()
        if (response.status === 428 && path.startsWith('/api/v1/rutinas/propuestas-ia/jornada-automatica?')
          && typeof problem.detail === 'string') {
          profileFields = problem.detail.split(',').filter((field: string) =>
            ['fechaNacimiento', 'pesoKg', 'estaturaCm', 'genero', 'nivelExperiencia'].includes(field))
        }
        if (typeof problem.codigo === 'string' && /^IMAGEN_[A-Z_]+$/.test(problem.codigo)) codigo = problem.codigo
        if (problem.codigo === 'EQUIPAMIENTO_PERSONALIZADO_INVALIDO') codigo = problem.codigo
        if (path === '/api/v1/usuarios/login' && response.status === 403
          && problem.detail === 'Debes verificar tu correo electrónico antes de iniciar sesión.') codigo = 'EMAIL_NOT_VERIFIED'
      } catch { /* Non-JSON errors retain their HTTP status. */ }
      const retry = response.status === 429 ? response.headers.get('Retry-After')?.trim() : undefined
      const seconds = retry ? (/^\d+$/.test(retry) ? Number(retry) : Math.max(0, Math.ceil((Date.parse(retry) - Date.now()) / 1000))) : NaN
      throw new ApiError(response.status, codigo, profileFields, Number.isFinite(seconds) ? seconds : undefined)
    }
    return response.status === 204 ? undefined as T : response.headers.get('Content-Type')?.startsWith('image/') ? await response.blob() as T : await response.json() as T
  } catch (cause) {
    if (cause instanceof TypeError || controller.signal.aborted
      || (typeof cause === 'object' && cause !== null && 'name' in cause && cause.name === 'AbortError')) throw new ApiError(0)
    throw cause
  } finally { clearTimeout(timer); options.signal?.removeEventListener('abort', cancel) }
}
export const post = (body: unknown): RequestInit => ({ method: 'POST', body: JSON.stringify(body) })
