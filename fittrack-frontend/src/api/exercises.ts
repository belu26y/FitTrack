import { i18n } from '../i18n'
import { useAuthStore } from '../stores/auth'
export const levels = ['PRINCIPIANTE', 'INTERMEDIO', 'AVANZADO'] as const
export type Level = typeof levels[number]
export interface Option { id: number; codigo: string | null; nombre: string }
export interface Media { tipo: 'IMAGEN' | 'GIF' | 'VIDEO'; recursoUrl: string; descripcion: string | null; orden?: number }
export interface Exercise {
  id: number; icono?: string; iconoElegido?: string | null; nombre: string; descripcion: string | null; instrucciones: string | null
  dificultad: Level; origen: 'SISTEMA' | 'PERSONALIZADO'; editable: boolean
  principales: Option[]; secundarios: Option[]; equipamientos: Option[]; multimedia: Media[]
  otroEquipamiento?: string | null
}
export interface ExerciseInput {
  nombre: string; icono?: string | null; descripcion: string; instrucciones: string; dificultad: Level
  principales: number[]; secundarios: number[]; equipamientos: number[]; multimedia: Media[]
  otroEquipamiento?: string
}
export interface Metadata { grupos: Option[]; equipamientos: Option[] }
export interface ExercisePage { contenido: Exercise[]; total: number; pagina: number; tamano: number }
export const metadata = () => useAuthStore().authorized<Metadata>('/api/v1/ejercicios/metadata')
export const listExercises = (params: URLSearchParams) => {
  params.set('idioma', i18n.global.locale.value)
  return useAuthStore().authorized<ExercisePage>(`/api/v1/ejercicios?${params}`)
}
export const getExercise = (id: string) => useAuthStore().authorized<Exercise>(`/api/v1/ejercicios/${encodeURIComponent(id)}?idioma=${i18n.global.locale.value}`)
export const saveExercise = (input: ExerciseInput, id?: number) => useAuthStore().authorized<Exercise>(`/api/v1/ejercicios${id ? `/${id}` : ''}`, { method: id ? 'PUT' : 'POST', body: JSON.stringify(input) })
const catalogPath = '/api/v1/admin/ejercicios'
export const saveCatalogExercise = (input: ExerciseInput, id?: number) => useAuthStore().authorized<Exercise>(
  id ? `${catalogPath}/${id}` : catalogPath, { method: id ? 'PUT' : 'POST', body: JSON.stringify(input) },
)
export const getCatalogExercise = (id: number) => useAuthStore().authorized<Exercise>(`${catalogPath}/${id}`)
export const setCatalogAvailability = (id: number, activo: boolean) => useAuthStore().authorized<void>(
  `${catalogPath}/${id}/estado`, { method: 'PATCH', body: JSON.stringify({ activo }) },
)
export type CatalogExercise = Pick<Exercise, 'id' | 'nombre' | 'principales'> & { nombreAlternativo?: string | null }
export const adminCatalog = (archived = false) => {
  const params = new URLSearchParams({ idioma: i18n.global.locale.value })
  if (archived) params.set('archivados','true')
  return useAuthStore().authorized<CatalogExercise[]>(`${catalogPath}?${params}`)
}
export const archiveExercise = (id: number) => useAuthStore().authorized<void>(`/api/v1/ejercicios/${id}`, { method: 'DELETE' })
export function exerciseErrors(input: ExerciseInput): string[] {
  const errors: string[] = []
  if (!input.nombre.trim() || input.nombre.trim().length > 150) errors.push('nombre')
  if (input.descripcion.length > 4000) errors.push('descripcion')
  if (input.instrucciones.length > 8000) errors.push('instrucciones')
  if (!levels.includes(input.dificultad)) errors.push('dificultad')
  if (!input.principales.length || input.principales.length > 30 || input.secundarios.length > 30
    || input.principales.some(id => input.secundarios.includes(id))) errors.push('principales')
  if (!input.equipamientos.length || input.equipamientos.length > 20) errors.push('equipamientos')
  if (input.multimedia.length > 8 || input.multimedia.some(m => {
    if (/^\/api\/v1\/ejercicios\/\d+\/imagenes\/[a-f0-9-]{36}\.(jpg|png|webp)$/.test(m.recursoUrl)) return false
    try { const u = new URL(m.recursoUrl); return u.protocol !== 'https:' || !!u.username || !!u.password || m.recursoUrl.length > 500 || (m.descripcion?.length ?? 0) > 250 || !['IMAGEN', 'GIF', 'VIDEO'].includes(m.tipo) }
    catch { return true }
  })) errors.push('multimedia')
  return errors
}

export const localImage = (url: string) => /^\/api\/v1\/ejercicios\/\d+\/imagenes\/[a-f0-9-]{36}\.(jpg|png|webp)$/.test(url)
export async function uploadImage(id: number, file: File) {
  const body = new FormData(); body.append('archivo', file)
  return useAuthStore().authorized<{ recursoUrl: string }>(`/api/v1/ejercicios/${id}/imagen`, { method: 'POST', body })
}
export const deleteImage = (id: number) => useAuthStore().authorized<void>(`/api/v1/ejercicios/${id}/imagen`, { method: 'DELETE' })
