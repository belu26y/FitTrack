import { onUnmounted, ref } from 'vue'
import { useAuthStore } from '../stores/auth'
import { ApiError } from './client'

const configuredLimit = Number(import.meta.env.VITE_ML_PREPARE_TIMEOUT_MS)

export function useMlReadiness(
  limitMs = Number.isFinite(configuredLimit) && configuredLimit >= 4000 && configuredLimit <= 180_000
    ? configuredLimit : 120_000,
  intervalMs = 4_000,
) {
  const auth = useAuthStore()
  const state = ref<'idle' | 'preparing' | 'ready' | 'timeout' | 'error'>('idle')
  let run: AbortController | undefined
  let next: ReturnType<typeof setTimeout> | undefined
  let deadline: ReturnType<typeof setTimeout> | undefined
  function stop() {
    run?.abort()
    run = undefined
    clearTimeout(next)
    clearTimeout(deadline)
  }
  function start() {
    if (run) return
    const current = new AbortController()
    run = current
    state.value = 'preparing'
    deadline = setTimeout(() => { state.value = 'timeout'; stop() }, limitMs)
    const wakeUrl = import.meta.env.VITE_ML_WAKE_URL
    if (wakeUrl) {
      // La respuesta opaca solo activa el servicio. Spring confirma la disponibilidad.
      void fetch(wakeUrl, { mode: 'no-cors', credentials: 'omit', cache: 'no-store',
        referrerPolicy: 'no-referrer', redirect: 'follow', signal: current.signal }).catch(() => {})
    }
    async function check() {
      try {
        const result = await auth.authorized<{ estado: string }>('/api/v1/ml/salud', { signal: current.signal })
        if (current.signal.aborted) return
        state.value = result.estado === 'OK' ? 'ready' : 'error'
        stop()
      } catch (error) {
        if (current.signal.aborted) return
        if (error instanceof ApiError && [0, 503, 504].includes(error.status)) {
          next = setTimeout(() => void check(), intervalMs)
        } else {
          state.value = 'error'
          stop()
        }
      }
    }
    void check()
  }
  onUnmounted(stop)
  return { state, start }
}
