# Recuperación y restablecimiento de contraseña — fase 4G

## Solicitud

`POST /api/v1/usuarios/contrasena/recuperacion/solicitar`

Entrada: objeto JSON con `correo`. Reutiliza ReenvioRequest: trim, minúsculas con Locale.ROOT, validación email y máximo 150 caracteres.

Para cualquier correo válido devuelve HTTP 200 y el mismo cuerpo:

```json
{"mensaje":"Si existe una cuenta local asociada al correo, se enviaron instrucciones para restablecer la contraseña."}
```

No informa existencia, proveedor, contraseña local, verificación, cooldown ni resultado SMTP. Una cuenta local puede solicitarlo independientemente de su verificación; el flujo no verifica el correo ni cambia el estado o rol de la cuenta.

Si existe contraseña local, bloquea el usuario con PESSIMISTIC_WRITE, comprueba el cooldown desde la solicitud más reciente, invalida tokens anteriores activos y persiste un nuevo hash. Si no existe usuario o su contrasena_hash es NULL, no crea tokens ni envía correo. No crea contraseñas para cuentas Google-only; una futura vinculación local requiere un flujo autenticado independiente.

El evento de envío se procesa AFTER_COMMIT. SMTP se ejecuta fuera del hilo HTTP mediante dos trabajadores y una cola de hasta 100 tareas. Esto evita que la latencia SMTP distinga una cuenta local de un correo inexistente. No se promete tiempo constante: consultas, locks y escritura de base de datos aún pueden producir diferencias medibles.

## Token y migración

V9 crea tokens_recuperacion_contrasena, separada de tokens_verificacion_correo, con FK ON DELETE CASCADE, hash único, fechas, CHECK e índice por usuario. V1–V8 no cambian.

Reutiliza TokenService: SecureRandom genera 32 bytes (256 bits), Base64URL sin padding produce 43 caracteres; SHA-256 hexadecimal produce 64 caracteres. Solo el hash se persiste. El original vive temporalmente en memoria y en el correo; nunca se devuelve por HTTP. Los eventos y RestablecimientoRequest tienen toString protegido. Los errores de transporte se registran sin excepción, destinatario, cuerpo, hash ni token.

Por defecto expira en 30 minutos. fecha_utilizacion y fecha_invalidacion impiden reutilización. Un token es válido solo antes de fecha_expiracion. Cooldown por defecto: 60 segundos; durante ese intervalo no se crea ni invalida ningún token.

## Restablecimiento

`POST /api/v1/usuarios/contrasena/recuperacion/restablecer`

Entrada: objeto JSON con `token` y `nuevaContrasena`. Son valores sensibles: no habilitar registro de cuerpos HTTP ni depuración SMTP en despliegues.

Valida formato del token, calcula SHA-256, busca el correo por hash y bloquea primero el usuario. Solo entonces vuelve a leer sus tokens: dos solicitudes concurrentes no pueden consumir el mismo token ni eludir cooldown. Login y Google login usan el mismo lock de usuario al crear sesiones.

Token inexistente, expirado, utilizado, invalidado o asociado a usuario sin contraseña local produce HTTP 400 y `Token inválido o expirado.`. Entradas mal formadas producen HTTP 400 sin reflejar valores sensibles.

La nueva contraseña usa PasswordConfig y PasswordBlocklistService existentes: Unicode NFC, entre 15 y 128 puntos de código, blocklist local y al menos una mayúscula (Lu), una minúscula (Ll), un dígito decimal (Nd) y puntuación o símbolo (P/S). Espacios, marcas combinantes y controles no cuentan como especial. PasswordEncoder guarda Argon2id con la configuración actual; no cambia compatibilidad BCrypt de login.

En una transacción cambia el hash, marca el token utilizado, invalida otros tokens activos y establece fecha_revocacion en todas las sesiones del usuario que aún no estaban revocadas (incluidas las ya expiradas). Conserva fechas de revocación previas. Un error de persistencia revierte toda la operación.

Devuelve HTTP 200:

```json
{"mensaje":"Contraseña restablecida. Inicia sesión nuevamente."}
```

No crea sesión ni devuelve JWT o refresh token. No cambia correoVerificado, bloqueo de login, estado ni rol.

Tras commit encola una notificación al correo registrado: informa el cambio y la revocación de sesiones, sin contraseña ni tokens. El fallo SMTP o una cola saturada no revierte ni convierte en error HTTP una contraseña ya cambiada. Solo registra una advertencia genérica. La solicitud también conserva el token confirmado si falla su envío; puede repetirse tras el cooldown.

## Configuración

| Variable | Propiedad | Valor por defecto |
| --- | --- | --- |
| FITTRACK_PASSWORD_RESET_DURATION | fittrack.auth.password-reset-duration | 30m |
| FITTRACK_PASSWORD_RESET_COOLDOWN | fittrack.auth.password-reset-cooldown | 60s |
| FITTRACK_APP_BASE_URL | fittrack.app.base-url | vacío; requiere configuración |
| FITTRACK_MAIL_FROM | fittrack.mail.from | vacío; requiere configuración |

Ambas duraciones deben ser positivas; configuración inválida impide el arranque. SMTP reutiliza FITTRACK_MAIL_HOST, FITTRACK_MAIL_PORT, FITTRACK_MAIL_USERNAME, FITTRACK_MAIL_PASSWORD, FITTRACK_MAIL_AUTH y FITTRACK_MAIL_STARTTLS. No se incorporan credenciales a archivos. Los timeouts SMTP existentes son de 5 segundos.

La URL base requiere HTTPS; admite HTTP solo para localhost, 127.0.0.1 o ::1. Rechaza credenciales, query y fragmento en la base. El enlace es `${FITTRACK_APP_BASE_URL}/restablecer-contrasena.html#token=...`. El fragmento evita transportar el token en el GET y sus logs de acceso.

## Límites del prototipo

- Esta fase implementa backend. El frontend debe servir restablecer-contrasena.html en la URL base configurada, leer y borrar el fragmento y enviar el token por POST; esa página aún no se incluye. Sin ese frontend, el enlace no permite completar el flujo desde un navegador.
- La cola es en memoria: una caída o saturación puede perder correos. No hay outbox durable ni reintentos automáticos. Requiere una fase posterior si se necesita entrega garantizada.
- Cooldown por cuenta no reemplaza rate limiting global o por IP; no hay protección distribuida contra abuso ni garantía de tiempo constante.
- No hay limpieza automática de tokens históricos; las consultas por usuario cargan su historial. Revisar retención e índices si crece el volumen.
- Revocar sesiones no invalida criptográficamente JWT ya emitidos; pueden conservar validez hasta su expiración (15 minutos). No se añade SecurityFilterChain ni filtro JWT en esta fase.
- La blocklist existente es local y limitada. No se consulta un corpus externo.
- Las pruebas automatizadas usan repositorios simulados y un gestor transaccional de prueba; no equivalen a una prueba de concurrencia sobre PostgreSQL real. La validación manual posterior sí comprobó V9 y el flujo extremo a extremo contra PostgreSQL 18.6 y un servidor SMTP local de captura. Todavía falta validar entrega mediante un proveedor SMTP real.

## Validación

Ejecutar desde fittrack-backend: `.\mvnw.cmd test`, `node --test src/test/js/verificar-correo.test.cjs` y `.\mvnw.cmd package`.

Los casos nuevos cubren respuesta genérica, Google-only, normalización, generación/hash, expiración, uso único, invalidación, cooldown, reglas Unicode/blocklist, Argon2id, revocación, ausencia de nuevas sesiones/tokens, eventos tras commit/rollback, fallos y saturación SMTP y contenido de notificación. La suite existente conserva las regresiones de registro, login, verificación y Google.

Resultado del 9 de noviembre de 2026: 174 pruebas Java, 0 fallos, 0 errores y 0 omitidas; 4 casos JS aprobados (Node informa 1 archivo de prueba). Package completo: BUILD SUCCESS, JAR ejecutable en target/fittrack-backend-0.0.1-SNAPSHOT.jar. Incluye 24 casos adicionales frente a los 150 existentes. git diff --check sin errores; V1–V8 y fittrack-ml sin cambios. No se hizo commit ni push.


### Validación manual extremo a extremo confirmada

Los siguientes resultados corresponden a la validación manual reportada por el responsable del proyecto, contra PostgreSQL 18.6 y un servidor SMTP local de captura.

#### Respaldo y aplicación de V9

- Se creó el respaldo previo `evidencias/fase-4g/fittrack_pre_v9.backup`. El backup no se incluye ni se versiona; `evidencias` está ignorado por Git.
- Antes de migrar, Flyway estaba en V8 y la tabla `tokens_recuperacion_contrasena` no existía.
- Spring Boot validó correctamente 9 migraciones, informó versión actual 8, ejecutó la migración `9 - recuperacion contrasena` y confirmó su aplicación. El esquema quedó en V9 y el backend inició correctamente en el puerto 8080.
- PostgreSQL confirmó las siete columnas: `id_token`, `id_usuario`, `token_hash`, `fecha_creacion`, `fecha_expiracion`, `fecha_utilizacion` y `fecha_invalidacion`.
- Se verificaron físicamente la PK `id_token`, la FK `id_usuario` a `usuarios(id_usuario)` con `ON DELETE CASCADE`, `UNIQUE token_hash`, el CHECK `fecha_expiracion > fecha_creacion` y el índice `idx_tokens_recuperacion_usuario`.

#### Solicitud y almacenamiento del token

- Se solicitó recuperación para un usuario local real y la respuesta HTTP fue genérica.
- El servidor SMTP local capturó el correo generado por el backend.
- El token generado tenía 43 caracteres Base64URL. Su SHA-256 calculado localmente tenía 64 caracteres y coincidió exactamente con `token_hash` en PostgreSQL. El token en claro no estaba persistido.
- La expiración registrada fue exactamente de 30 minutos. Antes del uso, `fecha_utilizacion` y `fecha_invalidacion` eran NULL.

#### Restablecimiento y comprobaciones posteriores

- Se restableció la contraseña mediante el token con una contraseña temporal válida de 15 caracteres. El endpoint respondió correctamente y SMTP capturó la notificación posterior al cambio.
- PostgreSQL confirmó `fecha_utilizacion` establecida, contraseña protegida con Argon2id y hash de 97 caracteres.
- La sesión activa previa quedó revocada; después del restablecimiento había 0 sesiones activas.
- Login con la nueva contraseña devolvió HTTP 403 porque el correo local seguía sin verificar. La contraseña fue aceptada y luego se aplicó la política de verificación de correo.
- Una contraseña deliberadamente incorrecta devolvió HTTP 401.
- Reutilizar el mismo token devolvió HTTP 400, confirmando su uso único.

No se incluyen contraseñas, tokens, hashes reales ni credenciales en este documento. La validación no elimina las limitaciones vigentes: los access JWT ya emitidos pueden seguir válidos hasta su expiración de 15 minutos, pendiente de la fase de SecurityFilterChain/filtro JWT; falta validar entrega con un proveedor SMTP real, y el cooldown por cuenta no reemplaza rate limiting global o por IP.
