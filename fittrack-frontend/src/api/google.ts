import type { GoogleCredential, GoogleIdentity } from '../types/google'
let loading: Promise<GoogleIdentity> | undefined
let initialized: GoogleIdentity | undefined
let active: ((response: GoogleCredential) => void) | undefined
export function loadGoogle(): Promise<GoogleIdentity> {
  if (window.google?.accounts.id) return Promise.resolve(window.google.accounts.id)
  if (loading) return loading
  loading = new Promise<GoogleIdentity>((resolve, reject) => {
    const script = document.createElement('script')
    const fail = () => { clearTimeout(timer); script.remove(); loading = undefined; reject(new Error('Google unavailable')) }
    const timer = setTimeout(fail, 15000)
    script.src = 'https://accounts.google.com/gsi/client'
    script.async = true
    script.onload = () => {
      const api = window.google?.accounts.id
      if (!api) { fail(); return }
      clearTimeout(timer); resolve(api)
    }
    script.onerror = fail
    document.head.append(script)
  })
  return loading
}
export function configureGoogle(api: GoogleIdentity, clientId: string, callback: (response: GoogleCredential) => void) {
  active = callback
  if (initialized !== api) {
    api.initialize({ client_id: clientId, callback: response => active?.(response), auto_select: false, ux_mode: 'popup' })
    initialized = api
  }
  return () => { if (active === callback) active = undefined }
}
