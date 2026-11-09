import { watch } from 'vue'
import { createI18n } from 'vue-i18n'
import es from './es.json'
import en from './en.json'
import { readPreference, savePreference } from '../stores/preferences'
const saved = readPreference('fittrack.locale')
const browser = navigator.language.toLowerCase().startsWith('en') ? 'en' : 'es'
export const i18n = createI18n({ legacy: false, locale: saved === 'en' || saved === 'es' ? saved : browser, fallbackLocale: 'es', messages: { es, en } })
watch(i18n.global.locale, value => { document.documentElement.lang = value; savePreference('fittrack.locale', value) }, { immediate: true })
