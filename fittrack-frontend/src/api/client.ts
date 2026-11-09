export class ApiError extends Error {
  constructor(public status: number) { super('API request failed') }
}
const base = (import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080').replace(/\/$/, '')
export async function request<T>(path: string, options: RequestInit = {}, token?: string): Promise<T> {
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), 15000)
  try {
    const headers = new Headers(options.headers)
    headers.set('Accept', 'application/json')
    if (options.body) headers.set('Content-Type', 'application/json')
    if (token) headers.set('Authorization', `Bearer ${token}`)
    const response = await fetch(`${base}${path}`, { ...options, headers, signal: controller.signal, cache: 'no-store', credentials: 'omit' })
    if (!response.ok) throw new ApiError(response.status)
    return response.status === 204 ? undefined as T : await response.json() as T
  } finally { clearTimeout(timer) }
}
export const post = (body: unknown): RequestInit => ({ method: 'POST', body: JSON.stringify(body) })
