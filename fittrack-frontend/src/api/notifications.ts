import { useAuthStore } from '../stores/auth'
export interface Notification { id: number; tipo: string; titulo: string; mensaje: string; fecha: string; leida: boolean; contexto: '/app/progreso' | null; inicioRachaRecuperacion?: string | null }
export interface NotificationPage { contenido: Notification[]; total: number; pagina: number; tamano: number }
export const getNotifications = (page = 0) => useAuthStore().authorized<NotificationPage>(`/api/v1/notificaciones?pagina=${page}&tamano=20`)
export const unreadCount = () => useAuthStore().authorized<{ noLeidas: number }>('/api/v1/notificaciones/no-leidas')
export const readNotification = (id: number) => useAuthStore().authorized<void>(`/api/v1/notificaciones/${id}/lectura`, { method: 'PUT' })
export const readAllNotifications = () => useAuthStore().authorized<void>('/api/v1/notificaciones/lectura', { method: 'PUT' })

export const getRecoveryPreference = () => useAuthStore().authorized<{ activa: boolean }>('/api/v1/notificaciones/preferencias/recuperacion')
export const saveRecoveryPreference = (activa: boolean) => useAuthStore().authorized<{ activa: boolean }>('/api/v1/notificaciones/preferencias/recuperacion', {
  method: 'PUT', body: JSON.stringify({ activa })
})
