export interface User { idUsuario: number; correo: string; rol: string }
export interface LoginRequest { correo: string; contrasena: string; dispositivo?: string }
export interface Session { accessToken: string; refreshToken: string; tipoToken: string; accessExpiresInSeconds: number; usuario: User }
