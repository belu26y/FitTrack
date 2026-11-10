import { createRouter, createWebHistory, type NavigationGuard } from 'vue-router'
import type { useAuthStore } from '../stores/auth'
export function sessionGuard(auth: ReturnType<typeof useAuthStore>): NavigationGuard {
  return async to => {
    await auth.bootstrap()
    if (to.meta.requiresAuth && !auth.authenticated) return '/login'
    if ((to.name === 'login' || to.meta.guestOnly) && auth.authenticated) return '/app'
    return true
  }
}
const resetPasswordView = () => import('../views/AccountView.vue')
const verifyEmailView = () => import('../views/VerifyEmailView.vue')

export const router = createRouter({ history: createWebHistory(), routes: [
  { path: '/', redirect: '/app' },
  { path: '/login', name: 'login', component: () => import('../views/LoginView.vue') },
  { path: '/registro', meta: { guestOnly: true }, component: () => import('../views/AccountView.vue'), props: { mode: 'register' } },
  { path: '/recuperar-contrasena', meta: { guestOnly: true }, component: () => import('../views/AccountView.vue'), props: { mode: 'recover' } },
  { path: '/restablecer-contrasena', component: resetPasswordView, props: { mode: 'reset' } },
  { path: '/restablecer-contrasena.html', component: resetPasswordView, props: { mode: 'reset' } },
  { path: '/verificar-correo', component: verifyEmailView },
  { path: '/verificar-correo.html', component: verifyEmailView },
  { path: '/app', name: 'dashboard', meta: { requiresAuth: true }, component: () => import('../views/DashboardView.vue') },
  { path: '/app/perfil', name: 'profile', meta: { requiresAuth: true }, component: () => import('../views/ProfileView.vue') },
  { path: '/:pathMatch(.*)*', component: () => import('../views/NotFoundView.vue') },
] })
