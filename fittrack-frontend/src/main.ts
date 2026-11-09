import { createApp, watch } from 'vue'
import { createPinia } from 'pinia'
import App from './App.vue'
import { i18n } from './i18n'
import { router, sessionGuard } from './router'
import { useAuthStore } from './stores/auth'
import './styles/main.css'
const app = createApp(App)
const pinia = createPinia()
app.use(pinia)
const auth = useAuthStore(pinia)
router.beforeEach(sessionGuard(auth))
watch(() => auth.authenticated, active => {
  if (auth.initialized && !active && router.currentRoute.value.meta.requiresAuth) void router.replace('/login')
})
app.use(i18n).use(router).mount('#app')
