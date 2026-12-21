import { useAuthStore } from '../stores/auth'
export interface TrainingProfile {
  antiguedad: string; constancia: string; lugar: string
  habitual: Record<string, number>; flexible: boolean; semanas: Record<string, Record<string, number>>
  casa: { ids: number[]; otro: string }; gimnasio: { ids: number[]; otro: string }
  prioridades: number[]; modalidad: string; variedad: string; organizacion: string
  favoritos: number[]; evitar: number[]; desconocidos: number[]
}
const path = '/api/v1/perfil/entrenamiento'
export const getTrainingProfile = () => useAuthStore().authorized<{ configuracion?: TrainingProfile; pendiente?: boolean }>(path)
export const putTrainingProfile = (config: TrainingProfile) => useAuthStore().authorized<{ configuracion: TrainingProfile }>(path,
  { method: 'PUT', body: JSON.stringify(config) })
export const weekdays = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'] as const
export function availability(config: TrainingProfile, today = new Date()) {
  const monday = new Date(today)
  monday.setDate(today.getDate() - (today.getDay() + 6) % 7)
  const key = [monday.getFullYear(), String(monday.getMonth() + 1).padStart(2, '0'), String(monday.getDate()).padStart(2, '0')].join('-')
  return { key, day: weekdays[(today.getDay() + 6) % 7], days: config.flexible ? config.semanas[key] ?? {} : config.habitual }
}
