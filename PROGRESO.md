# FitTrack — Registro de avance

Este archivo resume los principales hitos implementados antes y después de la incorporación formal de Git al proyecto.

> **Nota:** Git fue incorporado al flujo de desarrollo cuando el proyecto ya contaba con varios componentes implementados. El commit inicial representa el estado acumulado y validado del prototipo hasta ese momento; no se reconstruyeron commits históricos artificiales.

## Estado base registrado en Git

### Base de datos

- PostgreSQL como sistema gestor de base de datos.
- Migraciones gestionadas mediante Flyway.
- Migraciones V1 a V8 aplicadas y verificadas.
- Esquema funcional para usuarios, perfiles, objetivos, ejercicios, rutinas, planificación, sesiones de entrenamiento, análisis de progreso, notificaciones y solicitudes de rutina asistida por IA.
- Soporte posterior para seguridad de cuenta, verificación de correo e identidades federadas con Google.

### Módulo de inteligencia artificial

- Dataset de entrenamiento construido para el prototipo.
- Preparación y validación de datos.
- Comparación de modelos.
- Modelo Random Forest para priorización de ejercicios.
- Validación mediante particiones estrictas.
- Generación de rutina básica orientativa según datos generales del usuario.
- API del módulo de IA implementada con FastAPI.
- Pruebas automáticas del modelo, reglas de generación y API.

### Integración backend–IA

- Cliente HTTP desde Spring Boot hacia el servicio FastAPI.
- Endpoint de salud del servicio de IA.
- Solicitud de generación de rutina básica orientativa.
- Validaciones y pruebas de integración.

### Registro de usuarios

- Registro de usuario local.
- Normalización de correo electrónico.
- Asignación del rol `USUARIO`.
- Persistencia en PostgreSQL.
- Control de duplicidad.
- Validaciones de entrada.
- Pruebas automáticas y validación sobre base de datos real.

### Autenticación local

- Inicio de sesión mediante correo y contraseña.
- Emisión de access token JWT.
- Access token con duración de 15 minutos.
- Refresh token aleatorio de 256 bits.
- Persistencia únicamente del hash SHA-256 del refresh token.
- Sesiones con duración configurada de 30 días.
- Pruebas automáticas y validación extremo a extremo.

### Seguridad de cuenta y verificación de correo

- Contraseñas nuevas protegidas mediante Argon2id.
- Compatibilidad con credenciales BCrypt existentes.
- Migración progresiva de BCrypt a Argon2id después de una autenticación válida.
- Longitud mínima de contraseña de 15 caracteres Unicode para autenticación de un solo factor.
- Normalización Unicode NFC.
- Lista local de contraseñas bloqueadas.
- Control persistente de intentos fallidos.
- Bloqueo temporal tras múltiples intentos fallidos.
- Tokens de verificación de correo generados criptográficamente.
- Persistencia únicamente del hash SHA-256 de dichos tokens.
- Expiración e invalidación de tokens.
- Servicio SMTP configurable mediante variables de entorno.
- Página auxiliar de desarrollo para la verificación de correo.

### Inicio de sesión con Google

- Integración con Google Identity Services.
- Endpoint `POST /api/v1/usuarios/login/google`.
- Verificación del ID Token recibido desde Google.
- Validación de firma, issuer, audience y expiración.
- Uso del `sub` de Google como identificador estable del proveedor.
- Tabla `identidades_federadas` incorporada mediante Flyway V8.
- Usuarios creados mediante Google sin contraseña local.
- Asociación entre usuario FitTrack e identidad Google.
- Emisión posterior de JWT y refresh token propios de FitTrack.
- No persistencia del Google ID Token.

### Validación real de Google Sign-In

Se realizó una prueba extremo a extremo con una cuenta Google real:

1. Google Identity Services generó un ID Token.
2. El backend FitTrack recibió y validó el token.
3. Se creó un nuevo usuario FitTrack.
4. Se registró una identidad federada `GOOGLE`.
5. Se creó una sesión FitTrack.
6. Se emitieron access token y refresh token propios.
7. Un segundo inicio de sesión con la misma cuenta reutilizó el mismo usuario e identidad federada sin generar duplicados.

La base de datos confirmó:

- 2 usuarios totales.
- 1 identidad federada Google.
- 3 sesiones registradas después de la segunda autenticación Google.
- Hashes de refresh token de 64 caracteres.
- Usuario Google sin contraseña local.

## Incorporación de Git y GitHub

Se incorporó control de versiones formal al proyecto después de los hitos anteriores.

Primer commit:

`chore: establish FitTrack development baseline`

A partir de este punto, cada nueva fase validada del desarrollo tendrá su propio checkpoint en Git antes de continuar con la siguiente.
