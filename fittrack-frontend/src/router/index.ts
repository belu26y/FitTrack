import { createRouter, createWebHistory, type NavigationGuard } from 'vue-router'
import type { useAuthStore } from '../stores/auth'
export function sessionGuard(auth: ReturnType<typeof useAuthStore>): NavigationGuard {
  return async to => {
    await auth.bootstrap()
    if (to.meta.requiresAuth && !auth.authenticated) return '/login'
    if (to.name === 'login' && auth.authenticated) return '/app'
    return true
  }
}
export const router = createRouter({ history: createWebHistory(), routes: [
  { path: '/', redirect: '/app' },
  { path: '/login', name: 'login', component: () => import('../views/LoginView.vue') },
  { path: '/app', name: 'dashboard', meta: { requiresAuth: true }, component: () => import('../views/DashboardView.vue') },
  { path: '/:pathMatch(.*)*', component: () => import('../views/NotFoundView.vue') },
] })
