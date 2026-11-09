import { ref, watch } from 'vue'
import { defineStore } from 'pinia'
export type Theme = 'light' | 'dark' | 'system'
export function readPreference(key: string) { try { return localStorage.getItem(key) } catch { return null } }
export function savePreference(key: string, value: string) { try { localStorage.setItem(key, value) } catch { /* Preferences remain usable in memory. */ } }
export const usePreferencesStore = defineStore('preferences', () => {
  const saved = readPreference('fittrack.theme')
  const theme = ref<Theme>(saved === 'light' || saved === 'dark' ? saved : 'system')
  const media = matchMedia('(prefers-color-scheme: dark)')
  function apply() { document.documentElement.dataset.theme = theme.value === 'system' ? (media.matches ? 'dark' : 'light') : theme.value }
  media.addEventListener('change', apply)
  watch(theme, value => { savePreference('fittrack.theme', value); apply() }, { flush: 'sync' })
  apply()
  return { theme }
})
