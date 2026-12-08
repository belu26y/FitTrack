import { createRouter, createWebHistory, type NavigationGuard } from 'vue-router'
import type { useAuthStore } from '../stores/auth'
export function sessionGuard(auth: ReturnType<typeof useAuthStore>): NavigationGuard {
  return async to => {
    await auth.bootstrap()
    if (to.meta.requiresAuth && !auth.authenticated) return '/login'
    const admin = auth.user?.rol === 'ADMINISTRADOR'
    if (to.meta.adminOnly && !admin) return '/app'
    if (admin && (to.path === '/app' || to.path.startsWith('/app/'))) return '/admin'
    if ((to.name === 'login' || to.meta.guestOnly) && auth.authenticated) return admin ? '/admin' : '/app'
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
  { path: '/admin', meta: { requiresAuth: true, adminOnly: true }, component: () => import('../views/AdminView.vue') },
  { path: '/app/perfil', name: 'profile', meta: { requiresAuth: true }, component: () => import('../views/ProfileView.vue') },
  { path: '/app/preferencias', meta: { requiresAuth: true }, component: () => import('../views/PreferencesView.vue') },
  { path: '/app/rutinas', meta: { requiresAuth: true }, component: () => import('../views/RoutinesView.vue') },
  { path: '/app/rutinas/nueva', meta: { requiresAuth: true }, component: () => import('../views/RoutineEditorView.vue') },
  { path: '/app/rutinas/generar-ia', meta: { requiresAuth: true }, component: () => import('../views/GenerateIaView.vue') },
  { path: '/app/rutinas/:id', meta: { requiresAuth: true }, component: () => import('../views/RoutineEditorView.vue') },
  { path: '/app/entrenar', meta: { requiresAuth: true }, component: () => import('../views/TrainingReferenceView.vue') },
  { path: '/app/progreso', meta: { requiresAuth: true }, component: () => import('../views/ProgressView.vue') },
  { path: '/app/progreso/sesiones/:id', meta: { requiresAuth: true }, component: () => import('../views/SessionSummaryView.vue') },
  { path: '/app/entrenamientos/:id/pendiente', meta: { requiresAuth: true }, component: () => import('../views/SessionSummaryView.vue') },
  { path: '/app/entrenamientos/:id/resumen', meta: { requiresAuth: true }, component: () => import('../views/SessionSummaryView.vue') },
  { path: '/app/entrenamientos/:id/completar', name: 'session-complete', meta: { requiresAuth: true }, component: () => import('../views/SessionSummaryView.vue') },
  { path: '/app/notificaciones', meta: { requiresAuth: true }, component: () => import('../views/NotificationsView.vue') },
  { path: '/app/ejercicios', name: 'exercises', meta: { requiresAuth: true }, component: () => import('../views/ExercisesView.vue') },
  { path: '/app/ejercicios/nuevo', name: 'exercise-new', meta: { requiresAuth: true }, component: () => import('../views/ExerciseDetailView.vue') },
  { path: '/app/ejercicios/:id', name: 'exercise-detail', meta: { requiresAuth: true }, component: () => import('../views/ExerciseDetailView.vue') },
  { path: '/:pathMatch(.*)*', component: () => import('../views/NotFoundView.vue') },
] })
