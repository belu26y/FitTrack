import type { User } from './auth'
export interface Goal { idObjetivo: number; nombre: string }
export interface ProfileInput {
  nombre: string
  apellidos: string
  nombreUsuario: string
  fechaNacimiento: string
  estaturaCm: number | null
  pesoKg: number | null
  nivelExperiencia: string | null
  disponibilidadSemanal: number | null
  idsObjetivos: number[]
  genero: string | null
}
export interface Profile extends Omit<ProfileInput, 'idsObjetivos' | 'nombre' | 'apellidos' | 'nombreUsuario' | 'fechaNacimiento'> {
  identidad: User
  nombre: string | null
  apellidos: string | null
  nombreUsuario: string | null
  fechaNacimiento: string | null
  edad: number | null
  objetivos: Goal[]
  perfilCompleto: boolean
}
