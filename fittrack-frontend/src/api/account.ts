import { post, request } from './client'
export interface Registration { idUsuario: number; correo: string; estado: string; rol: string; correoVerificado: boolean }
interface Message { mensaje: string }
const base = '/api/v1/usuarios'
export const register = (correo: string, contrasena: string) => request<Registration>(`${base}/registro`, post({ correo, contrasena }))
export const resendVerification = (correo: string) => request<Message>(`${base}/reenviar-verificacion`, post({ correo }))
export const verifyEmail = (token: string) => request<Message>(`${base}/verificar-correo`, post({ token }))
export const recoverPassword = (correo: string) => request<Message & { esperaSegundos?: number }>(`${base}/contrasena/recuperacion/solicitar`, post({ correo }))
export const resetPassword = (token: string, nuevaContrasena: string) => request<Message>(`${base}/contrasena/recuperacion/restablecer`, post({ token, nuevaContrasena }))
export const validEmail = (value: string) => value.trim().length <= 150 && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value.trim())
export const normalizePassword = (value: string) => value.normalize('NFC')
export function passwordRequirements(value: string) {
  const password = normalizePassword(value)
  const length = [...password].length
  return {
    length: length >= 15 && length <= 128,
    uppercase: /\p{Lu}/u.test(password),
    lowercase: /\p{Ll}/u.test(password),
    number: /\p{Nd}/u.test(password),
    // Same P/S categories as backend; whitespace, combining marks and controls do not count.
    special: /[\p{P}\p{S}]/u.test(password),
  }
}
export const validPassword = (value: string) => Object.values(passwordRequirements(value)).every(Boolean)
export function fragmentToken(hash: string): string {
  const token = new URLSearchParams(hash.slice(1)).get('token') ?? ''
  return /^[A-Za-z0-9_-]{43}$/.test(token) ? token : ''
}
