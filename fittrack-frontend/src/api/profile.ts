import { useAuthStore } from '../stores/auth'
import type { Goal, Profile, ProfileInput } from '../types/profile'
export const getProfile = () => useAuthStore().authorized<Profile>('/api/v1/perfil')
export const getGoals = () => useAuthStore().authorized<Goal[]>('/api/v1/objetivos')
export const putProfile = (input: ProfileInput) => useAuthStore().authorized<Profile>('/api/v1/perfil/web', { method: 'PUT', body: JSON.stringify(input) })
export const profileGenders = ['HOMBRE', 'MUJER']
export function localDate(date = new Date()): string {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`
}
export function profileErrors(input: ProfileInput, today = new Date()): Partial<Record<keyof ProfileInput, string>> {
  const errors: Partial<Record<keyof ProfileInput, string>> = {}
  if (!input.nombre.trim() || input.nombre.trim().length > 100) errors.nombre = 'profile.required'
  if (!input.apellidos.trim() || input.apellidos.trim().length > 100) errors.apellidos = 'profile.required'
  if (!/^[a-zA-Z0-9_]{3,30}$/.test(input.nombreUsuario.trim())) errors.nombreUsuario = 'profile.aliasHelp'
  const birth = new Date(`${input.fechaNacimiento}T00:00:00`)
  const minimum = new Date(today); minimum.setFullYear(today.getFullYear() - 120)
  if (!/^\d{4}-\d{2}-\d{2}$/.test(input.fechaNacimiento) || Number.isNaN(birth.getTime())
    || localDate(birth) !== input.fechaNacimiento || input.fechaNacimiento > localDate(today)
    || input.fechaNacimiento < localDate(minimum)) errors.fechaNacimiento = 'profile.dateError'
  const decimal = (value: number | null, min: number, max: number) => value !== null && Number.isFinite(value) && value >= min && value <= max && Math.abs(value * 100 - Math.round(value * 100)) < 0.000001
  if (!decimal(input.estaturaCm, 50, 300)) errors.estaturaCm = 'profile.heightError'
  if (!decimal(input.pesoKg, 1, 500)) errors.pesoKg = 'profile.weightError'
  if (!['PRINCIPIANTE', 'INTERMEDIO', 'AVANZADO'].includes(input.nivelExperiencia ?? '')) errors.nivelExperiencia = 'profile.required'
  if (!Number.isInteger(input.disponibilidadSemanal) || input.disponibilidadSemanal! < 1 || input.disponibilidadSemanal! > 7) errors.disponibilidadSemanal = 'profile.required'
  if (!input.idsObjetivos.length || input.idsObjetivos.some(id => !Number.isInteger(id) || id <= 0)) errors.idsObjetivos = 'profile.goalsRequired'
  if (!profileGenders.includes(input.genero ?? '')) errors.genero = 'profile.genderRequired'
  return errors
}
