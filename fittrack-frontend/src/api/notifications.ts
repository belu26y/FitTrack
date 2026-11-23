import { useAuthStore } from '../stores/auth'
interface PeriodSummary {
  tipo: 'semanaCerrada' | 'mesCerrado'; inicio: string; fin: string; sesiones: number; dias: number; anteriores: number
  señales: { id: number; nombre: string; nombreEn?: string; estado: string; metrica: 'CARGA' | 'REPETICIONES'; referencia: number; antes: number; despues: number }[]
}
export function periodSummary(value?: string | null): PeriodSummary | undefined {
  if (!value) return
  try {
    const summary = JSON.parse(value)
    if (['semanaCerrada', 'mesCerrado'].includes(summary?.tipo) && Array.isArray(summary.señales)) return summary
  } catch { /* Legacy rows retain their stored title and message. */ }
}
export interface Notification { resumenPeriodo?: string | null; id: number; tipo: string; titulo: string; mensaje: string; fecha: string; leida: boolean; contexto: '/app/progreso' | null; inicioRachaRecuperacion?: string | null }
export interface NotificationPage { contenido: Notification[]; total: number; pagina: number; tamano: number }
export const getNotifications = (page = 0) => useAuthStore().authorized<NotificationPage>(`/api/v1/notificaciones?pagina=${page}&tamano=20`)
export const refreshPeriodSummaries = () => useAuthStore().authorized<void>(
  '/api/v1/progreso/tendencias/resumenes?zona=' + encodeURIComponent(Intl.DateTimeFormat().resolvedOptions().timeZone || 'America/La_Paz'),
  { method: 'POST' },
)
export const unreadCount = () => useAuthStore().authorized<{ noLeidas: number }>('/api/v1/notificaciones/no-leidas')
export const readNotification = (id: number) => useAuthStore().authorized<void>(`/api/v1/notificaciones/${id}/lectura`, { method: 'PUT' })
export const readAllNotifications = () => useAuthStore().authorized<void>('/api/v1/notificaciones/lectura', { method: 'PUT' })

export const getRecoveryPreference = () => useAuthStore().authorized<{ activa: boolean }>('/api/v1/notificaciones/preferencias/recuperacion')
export const saveRecoveryPreference = (activa: boolean) => useAuthStore().authorized<{ activa: boolean }>('/api/v1/notificaciones/preferencias/recuperacion', {
  method: 'PUT', body: JSON.stringify({ activa })
})
