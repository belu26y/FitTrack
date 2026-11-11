import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { ApiError, post, request } from '../api/client'
import type { LoginRequest, Session, User } from '../types/auth'
const key = 'fittrack.refresh'
export const useAuthStore = defineStore('auth', () => {
  const user = ref<User | null>(null)
  const accessToken = ref<string | null>(null)
  const initialized = ref(false)
  const loading = ref(false)
  const error = ref('')
  const authenticated = computed(() => !!user.value && !!accessToken.value)
  let refreshPromise: Promise<Session> | null = null
  let bootstrapPromise: Promise<void> | null = null
  let generation = 0
  function clearSession() {
    generation++
    user.value = null
    accessToken.value = null
    sessionStorage.removeItem(key)
  }
  function accept(session: Session) {
    if (!session.accessToken || !session.refreshToken || session.tipoToken !== 'Bearer' || !session.usuario?.correo) throw new Error('Invalid session')
    sessionStorage.setItem(key, session.refreshToken)
    accessToken.value = session.accessToken
    user.value = session.usuario
  }
  function refreshSession(): Promise<Session> {
    if (refreshPromise) return refreshPromise
    const refreshToken = sessionStorage.getItem(key)
    if (!refreshToken) {
      clearSession()
      return Promise.reject(new ApiError(401))
    }
    const current = generation
    refreshPromise = (async () => {
      try {
        const session = await request<Session>('/api/v1/usuarios/token/refresh', post({ refreshToken }))
        if (current === generation) accept(session)
        return session
      } catch (cause) {
        if (current === generation && cause instanceof ApiError && cause.kind === 'AUTH_ERROR') clearSession()
        throw cause
      } finally { refreshPromise = null }
    })()
    return refreshPromise
  }
  async function authorized<T>(path: string, options: RequestInit = {}): Promise<T> {
    const token = accessToken.value
    const current = generation
    try { return await request<T>(path, options, token ?? undefined) }
    catch (cause) {
      if (!(cause instanceof ApiError) || cause.kind !== 'AUTH_ERROR' || current !== generation) throw cause
      if (token === accessToken.value) await refreshSession()
      if (!accessToken.value || current !== generation) throw new ApiError(401)
      const retryToken = accessToken.value
      try { return await request<T>(path, options, retryToken) }
      catch (retryError) {
        if (retryError instanceof ApiError && retryError.kind === 'AUTH_ERROR'
          && current === generation && retryToken === accessToken.value) clearSession()
        throw retryError
      }
    }
  }
  async function fetchCurrentUser() {
    const current = generation
    const result = await authorized<User>('/api/v1/usuarios/me')
    if (current === generation) user.value = result
  }
  async function startSession(path: string, credentials: LoginRequest | { idToken: string; dispositivo: string }) {
    if (loading.value) throw new Error('Authentication in progress')
    loading.value = true
    error.value = ''
    clearSession()
    const current = generation
    try {
      const session = await request<Session>(path, post(credentials))
      if (current !== generation) return
      accept(session)
      await fetchCurrentUser()
    } catch (cause) {
      clearSession()
      error.value = cause instanceof ApiError && [400, 401, 403, 429].includes(cause.status) ? 'errors.credentials' : 'errors.connection'
      throw cause
    } finally { loading.value = false }
  }
  const login = (credentials: LoginRequest) => startSession('/api/v1/usuarios/login', credentials)
  const loginGoogle = (idToken: string) => startSession('/api/v1/usuarios/login/google', { idToken, dispositivo: 'FitTrack Web' })
  function bootstrap(): Promise<void> {
    if (bootstrapPromise) return bootstrapPromise
    bootstrapPromise = (async () => {
      loading.value = true
      try {
        if (sessionStorage.getItem(key)) { await refreshSession(); await fetchCurrentUser() }
      } catch { /* Authentication failures clear credentials in refreshSession or authorized. */ }
      finally { initialized.value = true; loading.value = false }
    })()
    return bootstrapPromise
  }
  async function logout() {
    loading.value = true
    const rotation = refreshPromise
    let refreshToken = sessionStorage.getItem(key)
    clearSession()
    error.value = ''
    // Wait for rotation before revoking the current refresh token.
    try { if (rotation) refreshToken = (await rotation).refreshToken } catch { /* Session already cleared. */ }
    try { if (refreshToken) await request<void>('/api/v1/usuarios/logout', post({ refreshToken })) }
    catch { /* Local logout succeeds even while offline. */ }
    finally { loading.value = false }
  }
  return { user, accessToken, initialized, loading, error, authenticated, login, loginGoogle, bootstrap, refreshSession, fetchCurrentUser, logout, clearSession, authorized }
})
