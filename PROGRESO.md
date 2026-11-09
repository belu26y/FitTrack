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


## Recuperación y restablecimiento de contraseña — Fase 4G

### Implementación

- Endpoints `POST /api/v1/usuarios/contrasena/recuperacion/solicitar` y `POST /api/v1/usuarios/contrasena/recuperacion/restablecer`.
- Respuesta de solicitud genérica, sin revelar existencia, proveedor, contraseña local ni verificación del usuario. Las cuentas Google-only no adquieren una contraseña local por este flujo.
- Flyway V9 incorpora `tokens_recuperacion_contrasena`, separada de los tokens de verificación de correo. V1–V8 permanecen intactas.
- Tokens aleatorios de 256 bits, Base64URL sin padding, persistidos únicamente mediante SHA-256, con uso único, invalidación y expiración configurable de 30 minutos por defecto.
- Cooldown configurable de 60 segundos por cuenta. Una nueva solicitud fuera del cooldown invalida tokens anteriores activos.
- Restablecimiento transaccional con las reglas de contraseña existentes, Unicode NFC y Argon2id; invalida otros tokens activos y revoca sesiones sin crear una sesión nueva ni devolver JWT o refresh token.
- Correos enviados después del commit y fuera del hilo HTTP. La notificación de cambio no contiene contraseña ni tokens; un fallo de correo no revierte el cambio confirmado.
- Validación automatizada registrada: 174 pruebas Java aprobadas, sin fallos, errores ni omisiones; 4 casos JS aprobados y package completo con BUILD SUCCESS.

### Validación manual real

Se completó la validación extremo a extremo contra PostgreSQL 18.6 y un servidor SMTP local de captura, según los resultados confirmados por el responsable del proyecto:

1. Se creó el backup pre-V9 `evidencias/fase-4g/fittrack_pre_v9.backup`. No se incluye ni se versiona; `evidencias` está ignorado por Git.
2. Antes de migrar, Flyway estaba en V8 y la tabla de recuperación no existía. Spring Boot validó las 9 migraciones, aplicó V9 correctamente y arrancó en el puerto 8080; el esquema quedó en V9.
3. PostgreSQL confirmó las siete columnas de la tabla: `id_token`, `id_usuario`, `token_hash`, `fecha_creacion`, `fecha_expiracion`, `fecha_utilizacion` y `fecha_invalidacion`. Se verificaron la PK, FK con ON DELETE CASCADE, UNIQUE del hash, CHECK de expiración y el índice `idx_tokens_recuperacion_usuario`.
4. La solicitud real para un usuario local devolvió una respuesta HTTP genérica y SMTP capturó el correo generado por el backend.
5. El token tenía 43 caracteres Base64URL. Su SHA-256 local de 64 caracteres coincidió exactamente con el hash persistido; no se almacenó el token en claro. La expiración fue exactamente de 30 minutos y las fechas de utilización e invalidación eran NULL antes del uso.
6. El restablecimiento con una contraseña temporal válida de 15 caracteres respondió correctamente. SMTP capturó la notificación posterior. PostgreSQL confirmó utilización del token, hash Argon2id de 97 caracteres, revocación de la sesión activa previa y 0 sesiones activas posteriores al reset.
7. Login con la nueva contraseña devolvió HTTP 403 por correo local todavía no verificado: la contraseña fue aceptada antes de aplicar esa política. Una contraseña incorrecta devolvió HTTP 401. Reutilizar el token devolvió HTTP 400, confirmando uso único.

### Limitaciones vigentes

- La revocación en base de datos no invalida criptográficamente access JWT ya emitidos; pueden conservar validez hasta su expiración de 15 minutos. Se abordará en la fase de SecurityFilterChain/filtro JWT.
- SMTP se validó con captura local; falta comprobar entrega mediante un proveedor SMTP real.
- Cooldown por cuenta no reemplaza rate limiting global o por IP.

El detalle del flujo, configuración y demás límites del prototipo está en [RECUPERACION_CONTRASENA.md](fittrack-backend/RECUPERACION_CONTRASENA.md). No se registran contraseñas, tokens, hashes reales ni credenciales.
