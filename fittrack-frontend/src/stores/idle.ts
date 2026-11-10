import { ref } from 'vue'
import { defineStore } from 'pinia'

export function idleSettings(timeout = import.meta.env.VITE_SESSION_IDLE_TIMEOUT_MINUTES, warning = import.meta.env.VITE_SESSION_IDLE_WARNING_MINUTES) {
  const minutes = Number(timeout)
  const timeoutMinutes = Number.isFinite(minutes) && minutes > 0 ? minutes : 30
  const notice = Number(warning)
  const warningMinutes = Number.isFinite(notice) && notice > 0 && notice < timeoutMinutes ? notice : Math.min(2, timeoutMinutes / 2)
  return { timeoutMs: timeoutMinutes * 60000, warningMs: warningMinutes * 60000 }
}

export const useIdleStore = defineStore('idle', () => {
  const warning = ref(false)
  const timedOut = ref(false)
  const settings = idleSettings()
  let timer: ReturnType<typeof setTimeout> | undefined
  let running = false
  let activityKey = ''
  let logoutKey = ''
  let lastActivity = 0
  let lastWrite = 0
  let logoutBaseline = 0
  let expire: (() => void) | undefined
  const events = ['pointerdown', 'keydown', 'touchstart', 'scroll'] as const
  const options = { capture: true, passive: true }
  function read(storage: Storage, key: string): number {
    try { const value = Number(storage.getItem(key)); return Number.isFinite(value) && value > 0 && value <= Date.now() ? value : 0 }
    catch { return 0 }
  }
  function write(storage: Storage, key: string, value: number) {
    try { storage.setItem(key, String(value)) } catch { /* Local timestamps still work without browser storage. */ }
  }
  function stop(clearSession = false) {
    running = false
    clearTimeout(timer); timer = undefined; warning.value = false
    for (const event of events) window.removeEventListener(event, interaction, options)
    window.removeEventListener('storage', storageChanged)
    window.removeEventListener('focus', reconcile)
    window.removeEventListener('pageshow', reconcile)
    document.removeEventListener('visibilitychange', visible)
    if (clearSession && activityKey) {
      try { sessionStorage.removeItem(activityKey) } catch { /* In-memory state is already cleared. */ }
      try { sessionStorage.removeItem(logoutKey) } catch { /* Only synchronization timestamps are stored here. */ }
    }
  }
  function finish(broadcast: boolean) {
    if (!running) return
    const callback = expire
    if (broadcast) write(localStorage, logoutKey, Date.now())
    stop(true); timedOut.value = true
    callback?.()
  }
  function reconcile() {
    if (!running) return
    clearTimeout(timer)
    if (read(localStorage, logoutKey) > logoutBaseline) { finish(false); return }
    const shared = read(localStorage, activityKey)
    if (shared > lastActivity) {
      lastActivity = shared
      write(sessionStorage, activityKey, lastActivity)
    }
    const remaining = settings.timeoutMs - (Date.now() - lastActivity)
    if (remaining <= 0) { finish(true); return }
    warning.value = remaining <= settings.warningMs
    timer = setTimeout(reconcile, Math.min(warning.value ? remaining : remaining - settings.warningMs, 2147483647))
  }
  function recordActivity() {
    if (!running) return
    const now = Date.now()
    if (!warning.value && now - lastWrite < 1000 && now - lastActivity < settings.timeoutMs) { lastActivity = now; return }
    // Check elapsed wall time before accepting input after sleep; expired sessions cannot be revived.
    if (now - lastActivity >= settings.timeoutMs || read(localStorage, logoutKey) > logoutBaseline) reconcile()
    if (!running) return
    lastActivity = Date.now()
    warning.value = false
    if (lastActivity - lastWrite >= 1000) {
      lastWrite = lastActivity
      write(sessionStorage, activityKey, lastActivity)
      write(localStorage, activityKey, lastActivity)
      reconcile()
    }
  }
  function interaction(event: Event) { if (event.isTrusted) recordActivity() }
  function visible() { if (document.visibilityState === 'visible') reconcile() }
  function storageChanged(event: StorageEvent) {
    if (event.storageArea && event.storageArea !== localStorage) return
    if (event.key === activityKey || event.key === logoutKey) reconcile()
  }
  function start(userId: number, onExpire: () => void) {
    const key = `fittrack.idle.activity.${userId}`
    if (running && key === activityKey) return
    stop()
    activityKey = key; logoutKey = `fittrack.idle.logout.${userId}`; expire = onExpire
    const restored = read(sessionStorage, activityKey)
    logoutBaseline = restored ? read(sessionStorage, logoutKey) : read(localStorage, logoutKey)
    lastActivity = restored || Date.now()
    lastWrite = 0; running = true; timedOut.value = false
    if (!restored) {
      write(sessionStorage, logoutKey, logoutBaseline)
      write(sessionStorage, activityKey, lastActivity)
      write(localStorage, activityKey, lastActivity)
    }
    for (const event of events) window.addEventListener(event, interaction, options)
    window.addEventListener('storage', storageChanged)
    window.addEventListener('focus', reconcile)
    window.addEventListener('pageshow', reconcile)
    document.addEventListener('visibilitychange', visible)
    reconcile()
  }
  return { warning, timedOut, start, stop, recordActivity }
})
