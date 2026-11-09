# Sesiones, refresh y logout — fase 4H

## Credenciales y persistencia

El access token es el JWT HS256 existente: conserva sus claims y duración de 900 segundos (15 minutos).
El refresh token es una credencial opaca generada por `TokenService` con SecureRandom: 32 bytes (256 bits), Base64URL sin padding.
Solamente su SHA-256 hexadecimal se consulta y persiste en `sesiones_usuario.refresh_token_hash`.
Los DTO ocultan credenciales en `toString`; el servicio y controlador no registran tokens ni hashes.
Usar HTTPS y almacenamiento seguro en los futuros clientes. No habilitar logs de cuerpos HTTP ni parámetros SQL con credenciales.

## POST /api/v1/usuarios/token/refresh

Cuerpo: `{"refreshToken":"<credencial>"}`. No admite otros campos.
Valida 43 caracteres Base64URL y codificación canónica de 32 bytes antes de acceder a BD.
Devuelve 200 con el mismo contrato de login: `accessToken`, `refreshToken`, `tipoToken`, `accessExpiresInSeconds`, `usuario`.
La respuesta lleva `Cache-Control: no-store` y `Pragma: no-cache`.

La operación transaccional busca únicamente por SHA-256. Primero consulta el correo asociado sin cargar la entidad sesión,
adquiere el bloqueo pesimista de usuario existente y vuelve a buscar la sesión por hash con `PESSIMISTIC_WRITE`.
Este orden coincide con login y recuperación de contraseña, que revoca sesiones dentro del bloqueo de usuario.
Comprueba sesión no revocada, expiración estrictamente posterior al instante actual, usuario existente y ACTIVO,
correo verificado, rol existente y activo, y ausencia de bloqueo temporal vigente.

Emite un access JWT nuevo y genera un refresh nuevo. Sustituye el hash en la misma fila y fuerza el flush antes de devolver credenciales.
El commit de la transacción confirma la rotación; si falla la persistencia, no se devuelven credenciales.
El hash anterior desaparece. No hay período de gracia ni reuso del refresh anterior.
Los rechazos de credencial malformada, inexistente, rotada, revocada, expirada o de cuenta no disponible comparten
401 y `Refresh token inválido o expirado.`. JSON inválido o campos adicionales producen 400 genérico.
Los errores de persistencia producen 500 genérico, sin contenido de la excepción.

## Expiración absoluta

Se conservan exactamente `fecha_creacion` y `fecha_expiracion` originales.
Con la configuración actual, el refresh vence a los 30 días desde login, aunque se rote muchas veces.
No hay ventana móvil. Refresh renueva credenciales, no extiende la sesión indefinidamente.
Al alcanzar el límite se requiere nuevo login. Los JWT emitidos conservan sus 15 minutos completos;
pueden vencer después del límite de refresh si se emitieron cerca de ese límite.

## POST /api/v1/usuarios/logout

Cuerpo: `{"refreshToken":"<credencial>"}`. Usa la misma validación y orden de bloqueo.
Revoca la sesión encontrada estableciendo `fecha_revocacion` una sola vez, incluso si ya expiró.
Devuelve siempre 204 sin cuerpo para credenciales con formato válido, existan o no, incluso ya rotadas o revocadas.
Repetir logout conserva la fecha de revocación. No devuelve credenciales ni revela existencia de sesión.
Un refresh revocado no puede renovarse. Un token anterior ya rotado no revoca la sesión con su credencial nueva:
el cliente debe conservar el refresh más reciente.

## Concurrencia y revocación masiva

Dos solicitudes del mismo refresh se serializan por usuario y sesión. Tras confirmar la primera rotación,
la segunda búsqueda bloqueada ya no encuentra el hash anterior y rechaza el refresh.
Logout compite con refresh bajo los mismos locks: el primero confirmado determina si el otro encuentra la credencial.
Las pruebas unitarias simulan una lectura inicial anterior al commit y una segunda búsqueda posterior a la rotación;
también verifican las anotaciones de transacción y lock. No sustituyen una prueba concurrente con PostgreSQL real.

`SesionUsuarioRepository.revocarActivas(usuario, ahora)` ya permite revocar todas las sesiones sin revocación previa.
Recuperación de contraseña lo utiliza dentro de su transacción, después de bloquear al usuario.
Los futuros llamadores deben mantener ese orden y transacción; el usuario objetivo debe proceder de autenticación confiable.
No se expone logout-all público: un correo o ID enviado por el cliente no autentica al usuario.
El endpoint se incorporará después de `SecurityFilterChain` y autenticación JWT Bearer.

## Límites actuales

No hay `SecurityFilterChain`, filtro Bearer/JWT ni validación Bearer global para proteger recursos generales en esta fase.
Logout y recuperación revocan refresh, pero los access JWT ya emitidos son stateless y conservan validez hasta su expiración de 15 minutos.
Todavía no existe blacklist ni revocación inmediata de access JWT; la protección Bearer pertenece a una fase posterior.
No se guarda historial de hashes ni se detectan familias de refresh robados; reutilizar el anterior se rechaza sin revocar el nuevo.
Una respuesta de refresh perdida tras el commit exige nuevo login si el cliente no recibió la credencial nueva.
El bloqueo por usuario también serializa renovaciones de sus distintas sesiones.
No se cambian migraciones V1–V9, frontend, algoritmo JWT, duración ni claims existentes.

## Comprobaciones

Desde `fittrack-backend`: `./mvnw.cmd test`, `node --test src/test/js/verificar-correo.test.cjs`, `./mvnw.cmd package`.
`SesionTests` cubre rotación, hashes, expiración absoluta, reutilización, cuenta, logout, contratos HTTP y errores.
La suite Java incluye regresiones de registro, login local, Google, verificación y recuperación.

### Pruebas automatizadas reportadas

La implementación de esta fase reportó 192 pruebas Java aprobadas y 4 casos JS aprobados.
Estos resultados se distinguen de la validación manual real descrita a continuación; no se ejecutaron de nuevo para esta actualización documental.

### Validación manual real — 9 de noviembre de 2026

Validación realizada contra el backend Spring Boot 4.1.2, Java 21 y PostgreSQL 18.6, según los resultados proporcionados por el responsable del proyecto.
Flyway validó correctamente las 9 migraciones. El esquema permaneció en V9 y no se creó una migración en esta fase.
No se incluyen tokens ni hashes reales en este registro.

Se creó una sesión controlada exclusivamente para la prueba:

| Dato | Valor |
| --- | --- |
| `id_sesion` | `4` |
| `id_usuario` | `2` |
| Dispositivo | `PowerShell - control refresh 4H` |
| `fecha_creacion` | `2026-11-09 15:51:11.235088-04` |
| `fecha_expiracion` original | `2026-12-09 15:51:11.235088-04` |

El refresh inicial fue aleatorio de 256 bits, Base64URL de 43 caracteres. PostgreSQL almacenó únicamente su SHA-256 hexadecimal de 64 caracteres.

1. **Primer refresh:** `POST /api/v1/usuarios/token/refresh` respondió con HTTP exitoso, access token y refresh nuevo.
   El refresh nuevo tenía 43 caracteres y era distinto del anterior; el access token tenía duración de 900 segundos.
   PostgreSQL confirmó la sustitución de `refresh_token_hash` en la sesión 4: el SHA-256 calculado del refresh nuevo coincidió con el persistido y el hash del anterior dejó de coincidir.
   `fecha_expiracion` permaneció exactamente en `2026-12-09 15:51:11.235088-04` y `fecha_revocacion` seguía NULL.
   La rotación no extendió el límite absoluto original de 30 días.
2. **Reutilización del refresh anterior:** después de la rotación, el refresh previo recibió HTTP 401 y no se emitieron nuevos tokens.
3. **Segunda rotación:** el refresh vigente de la primera rotación fue aceptado.
   Se recibieron access token de 900 segundos y otro refresh de 43 caracteres, distinto del inmediatamente anterior.
4. **Logout:** `POST /api/v1/usuarios/logout`, con el refresh vigente de la segunda rotación, respondió HTTP 204 No Content.
   PostgreSQL confirmó `fecha_revocacion = 2026-11-09 16:10:59.374684-04` en la sesión 4 y conservó la expiración original.
   La revocación quedó persistida en la fila de la sesión.
5. **Refresh posterior al logout:** el último refresh fue rechazado con HTTP 401 al pertenecer a una sesión revocada.
6. **Logout repetido:** usando el mismo refresh de la sesión ya revocada, el endpoint volvió a responder HTTP 204, confirmando idempotencia.

El flujo E2E comprobado fue secuencial: sesión válida → refresh #1 → rotación → sustitución del hash en PostgreSQL
→ preservación del vencimiento absoluto → refresh antiguo rechazado con 401 → refresh vigente aceptado
→ segunda rotación → logout 204 → persistencia de `fecha_revocacion` → refresh posterior al logout rechazado con 401 → logout repetido 204.

**Alcance pendiente:** no se probaron manualmente contra PostgreSQL dos solicitudes exactamente paralelas sobre el mismo refresh.
La implementación utiliza bloqueo pesimista y existen pruebas automatizadas relacionadas; el E2E secuencial no valida concurrencia simultánea real.
Se mantienen las limitaciones de access JWT, protección Bearer y logout-all público descritas arriba.
