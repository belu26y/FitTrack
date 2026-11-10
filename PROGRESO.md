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

- La revocación en base de datos no invalida criptográficamente access JWT ya emitidos; pueden conservar validez hasta su expiración de 15 minutos. Esta limitación se mantiene tras la Fase 4I, sin blacklist ni revocación inmediata.
- SMTP se validó con captura local; falta comprobar entrega mediante un proveedor SMTP real.
- Cooldown por cuenta no reemplaza rate limiting global o por IP.

El detalle del flujo, configuración y demás límites del prototipo está en [RECUPERACION_CONTRASENA.md](fittrack-backend/RECUPERACION_CONTRASENA.md). No se registran contraseñas, tokens, hashes reales ni credenciales.

## Renovación de sesión, rotación de refresh y logout — Fase 4H completada

### Implementación

- Endpoints `POST /api/v1/usuarios/token/refresh` y `POST /api/v1/usuarios/logout`.
- Refresh transaccional con validación de formato, búsqueda por SHA-256, bloqueo pesimista y rotación obligatoria de la credencial.
- Refresh aleatorio de 256 bits, Base64URL de 43 caracteres; persistencia exclusiva de SHA-256 hexadecimal de 64 caracteres.
- Expiración absoluta original de 30 días, sin extensión por refresh. Access JWT conserva su duración de 900 segundos (15 minutos).
- Logout revoca la sesión en persistencia y responde 204 sin credenciales; su repetición es idempotente.
- Revocación global con soporte interno existente; endpoint público diferido hasta disponer de autenticación Bearer confiable.
- Esquema V9 conservado, sin nueva migración en esta fase.

### Pruebas automatizadas reportadas

- 192 pruebas Java aprobadas y 4 casos JS aprobados, según el reporte de implementación de la fase.
- Estos resultados son previos a esta actualización documental; no se ejecutaron nuevamente como parte de ella.

### Validación manual real

El 9 de noviembre de 2026 se completó un E2E secuencial contra Spring Boot 4.1.2, Java 21 y PostgreSQL 18.6,
según los resultados proporcionados por el responsable del proyecto. Flyway validó las 9 migraciones y el esquema permaneció en V9.

Se utilizó una sesión controlada exclusivamente para la prueba: `id_sesion = 4`, `id_usuario = 2`,
dispositivo `PowerShell - control refresh 4H`, creada en `2026-11-09 15:51:11.235088-04`
y con expiración original `2026-12-09 15:51:11.235088-04`.

1. El primer refresh respondió con HTTP exitoso, access token de 900 segundos y refresh nuevo de 43 caracteres, distinto del anterior.
2. PostgreSQL confirmó sustitución del hash, coincidencia con el SHA-256 del refresh nuevo y ausencia de coincidencia del hash anterior.
   La expiración se mantuvo exactamente en `2026-12-09 15:51:11.235088-04`; la revocación seguía NULL.
3. Reutilizar el refresh antiguo devolvió HTTP 401 sin emitir tokens. El refresh vigente permitió una segunda rotación exitosa,
   con otro refresh de 43 caracteres distinto del anterior y access token de 900 segundos.
4. Logout con la credencial vigente devolvió HTTP 204 No Content. PostgreSQL confirmó
   `fecha_revocacion = 2026-11-09 16:10:59.374684-04`, conservando la expiración original.
5. Refresh después del logout devolvió HTTP 401. Repetir logout con el mismo refresh devolvió HTTP 204.

El flujo comprobó sesión válida, dos rotaciones, sustitución del hash, preservación del vencimiento absoluto,
rechazo del refresh antiguo, revocación persistida, rechazo posterior al logout e idempotencia de logout.
No se incluyen tokens ni hashes reales.

### Limitaciones pendientes

- Los access JWT emitidos son stateless y siguen siendo válidos hasta su expiración de 15 minutos tras logout; no existe blacklist ni revocación inmediata.
- No se probaron manualmente dos solicitudes exactamente paralelas sobre el mismo refresh contra PostgreSQL.
  Hay bloqueo pesimista y pruebas automatizadas relacionadas, pero el E2E manual fue secuencial.
- Al cierre de la Fase 4H todavía no existían `SecurityFilterChain` ni filtro Bearer/JWT para proteger recursos generales; ambos se incorporaron y validaron en la Fase 4I descrita a continuación.
- Logout global conserva soporte interno; el endpoint público sigue diferido tras la Fase 4I, aunque ya existe autenticación Bearer confiable.

Detalle y alcance de la validación en [SESIONES_REFRESH_LOGOUT.md](fittrack-backend/SESIONES_REFRESH_LOGOUT.md).

## Seguridad Bearer/JWT, usuario autenticado y CORS — Fase 4I completada

### Implementación

- Entorno: Spring Boot 4.1.2, Java 21 y PostgreSQL 18.6.
- `SecurityFilterChain` y filtro Bearer/JWT con el `TokenService` existente; HS256, claims, secreto configurado y duración de 900 segundos conservados.
- Validación criptográfica y del usuario actual, estado de cuenta, correo verificado, bloqueo temporal y rol activo; principal inmutable y authorities por rol.
- Allowlist explícita de endpoints públicos, protección general del resto y respuestas genéricas diferenciadas 401/403.
- `GET /api/v1/usuarios/me` reutiliza el DTO seguro de login y obtiene la identidad del contexto autenticado.
- API stateless, sin cookies de autenticación, formulario ni HTTP Basic. CORS configurable mediante `FITTRACK_CORS_ALLOWED_ORIGINS`, por defecto `http://localhost:5173`, sin comodines ni credentials.
- Flyway V1–V9 intactas, sin V10 ni cambios de esquema; `fittrack-ml` intacto.

### Pruebas automatizadas

- `.\mvnw.cmd test`: 201 pruebas Java aprobadas, 0 fallos, 0 errores y 0 omitidas.
- Pruebas JS: 4 casos aprobados, dentro de 1 prueba Node.
- Resultados registrados antes de este cierre documental; no se ejecutaron nuevamente para actualizar estos documentos.

### Empaquetado exitoso

- `.\mvnw.cmd package`: BUILD SUCCESS, con 201 pruebas Java aprobadas, sin fallos, errores ni omisiones.
- JAR ejecutable generado correctamente: `fittrack-backend/target/fittrack-backend-0.0.1-SNAPSHOT.jar`.
- El bloqueo anterior del JAR quedó resuelto al detener el backend local y repetir el empaquetado.

### Validación manual real y resultados

El 9 de noviembre de 2026 se validó el flujo contra el backend Spring Boot real, según los resultados proporcionados por el responsable del proyecto.

Sesión controlada: `id_sesion = 5`, `id_usuario = 2`, dispositivo `PowerShell - control Bearer 4I`, `fecha_creacion = 2026-11-09 16:41:25.343291-04` y `fecha_expiracion = 2026-12-09 16:41:25.343291-04`.

1. `POST /api/v1/usuarios/token/refresh` continuó público después de incorporar Spring Security: devolvió access token de 900 segundos y refresh token de 43 caracteres.
2. `GET /api/v1/usuarios/me` con Bearer válido devolvió HTTP 200, `idUsuario = 2`, correo presente, `rol = USUARIO` y `Cache-Control: no-store`. La identidad procede del contexto autenticado, no de parámetros del cliente.
3. `/me` sin Bearer devolvió HTTP 401.
4. `/me` con Bearer malformado que no era un JWT válido devolvió HTTP 401 sin exponer detalles internos.
5. Preflight desde `http://localhost:5173`, solicitando GET y headers Authorization y Content-Type, devolvió HTTP 200, `Access-Control-Allow-Origin: http://localhost:5173` y métodos permitidos `GET,POST,PUT,PATCH,DELETE,OPTIONS`.
6. Preflight desde `http://evil.example` devolvió HTTP 403; el origen no autorizado no obtuvo permiso CORS.

Flujo validado: refresh público → access JWT válido → Bearer válido → `/me` 200 → identidad autenticada correcta → Bearer ausente 401 → Bearer inválido 401 → CORS localhost:5173 permitido → origen no autorizado rechazado 403.

Esta validación manual no declara pruebas adicionales de login local/Google, correo, recuperación, logout, expiración ni integración Vue/Vite en navegador. No se incluyen tokens, hashes ni secretos reales.

### Limitaciones pendientes

- Logout y recuperación de contraseña no invalidan instantáneamente access JWT ya emitidos; pueden seguir funcionando hasta un máximo de 15 minutos.
- No existe blacklist de access JWT.
- Logout-all público continúa diferido.
- La autorización granular por rol de módulos futuros todavía no está implementada; se incorporará cuando existan esos módulos.
- Esta fase valida autenticación Bearer y protección general, no toda la lógica funcional futura del sistema.

Arquitectura, rutas, contrato y alcance detallados en [SEGURIDAD_BEARER_CORS.md](fittrack-backend/SEGURIDAD_BEARER_CORS.md).


## Frontend F1 + F1.1 completados — 9 de noviembre de 2026

### Implementación F1

Se creó `fittrack-frontend/` con Vue 3, TypeScript, Vite, Vue Router, Pinia, Vue I18n, ESLint, Vitest y pnpm. Incluye login local contra Spring Boot real, access JWT en memoria, refresh únicamente en `sessionStorage`, restauración de sesión, rotación de refresh, consulta `/api/v1/usuarios/me`, logout, guard global, `/login`, `/app` protegida y fallback 404. Se implementaron tema claro/oscuro/sistema, ES/EN y responsive. El dashboard es una shell inicial sin métricas inventadas; Google solo aparece como funcionalidad próxima y deshabilitada.

### Refinamiento visual F1.1

Identidad FitTrack violeta/azul, superficies azul-negro en oscuro y blanco/lavanda en claro, conservando la composición hero + formulario. Preferencias integradas en la card y disponibles en la shell con controles segmentados de idioma y apariencia. Logo oficial integrado mediante `BrandLogo.vue`, sin alteración del archivo ni de su proporción.

### Pruebas automatizadas y controles del cierre

Resultados reales ya obtenidos: 14 pruebas aprobadas, lint sin errores ni advertencias, typecheck correcto, build correcto y `git diff --check` correcto. Las pruebas unitarias simulan red. No se repitieron pruebas de código para este cierre exclusivamente documental.

Backend, `fittrack-ml` y migraciones V1–V9 permanecieron intactos. No se detectaron secretos; `node_modules` y `dist` permanecen ignorados. Sin commit ni push.

### Validación manual real

Realizada el 9 de noviembre de 2026 en Chrome con backend Spring Boot en `http://localhost:8080`, frontend Vite en `http://localhost:5173` y PostgreSQL reales, según los resultados proporcionados por la responsable del proyecto.

Cuenta local controlada creada exclusivamente para pruebas frontend: `id_usuario = 3`, correo `yara.frontend@fittrack.test`, estado `ACTIVO` y correo verificado para permitir la prueba. No se documentan contraseña ni tokens.

1. **Login:** desde `/login` se autenticó contra Spring Boot real, se recibieron las credenciales esperadas y se navegó automáticamente a `/app`. Se mostraron sesión activa, correo correcto y rol `USUARIO`.
2. **Ruta protegida e identidad:** `/app` accesible tras autenticar, con usuario obtenido mediante Bearer + `/api/v1/usuarios/me`.
3. **Restauración:** `Ctrl + F5` en `/app` mantuvo la ruta, autenticación, correo y rol; flujo validado: refresh en `sessionStorage` → `/api/v1/usuarios/token/refresh` → rotación → nuevo access JWT → `/api/v1/usuarios/me` → sesión restaurada.
4. **Logout:** Cerrar sesión devolvió a `/login` y eliminó la sesión local, access en memoria y refresh del frontend.
5. **Guard después del logout:** al abrir manualmente `http://localhost:5173/app`, redirigió a `/login`; no permitió acceso sin autenticación.
6. **Autocompletado:** Chrome volvió a mostrar correo y contraseña después del logout, pero en incógnito los campos estaban vacíos. Corresponde al gestor/autocompletado del navegador, no a persistencia de contraseña de FitTrack. La aplicación no guarda contraseñas ni access en localStorage; tema e idioma son preferencias no sensibles.
7. **Visual:** se validaron logo oficial, identidad violeta/azul, tema oscuro, composición hero + formulario, Preferencias integradas, renderizado del login y shell autenticada.

### Limitaciones pendientes

- Refresh accesible a JavaScript en `sessionStorage`, con riesgo ante XSS; pendiente migrar a cookies HttpOnly/BFF u otra arquitectura equivalente.
- Google Sign-In todavía no integrado en frontend.
- Sin interfaces web de registro, verificación de correo ni recuperación/restablecimiento de contraseña.
- Dashboard funcional, rutinas, entrenamientos, progreso, objetivos e IA aún no implementados en frontend.
- Responsive exhaustivo y accesibilidad manual detallada pendientes. No se declaran pruebas específicas de tamaños móviles/tablet ni auditoría exhaustiva; tampoco validación manual adicional de tema claro/sistema, todos los cambios ES/EN, expiración/401, logout sin red o 404.

Documentación de ejecución, arquitectura, autenticación, refinamiento visual y validación en [README frontend](fittrack-frontend/README.md).


## Frontend F2 implementado — 9 de noviembre de 2026

Se incorporaron UI de registro, aviso posterior sin auto-login, verificación de correo, reenvío con cooldown visual, recuperación no enumerativa y restablecimiento con confirmación de contraseña solo frontend. Se inspeccionaron los contratos reales y la política NFC de 15–128 puntos de código; la blocklist sigue en backend.

Nuevas rutas públicas: `/registro`, `/verificar-correo`, `/recuperar-contrasena`, `/restablecer-contrasena`; alias `/verificar-correo.html` y `/restablecer-contrasena.html` conservan los enlaces backend `#token=...`. Tokens leídos en memoria y eliminados de la URL. Login/registro/recuperación redirigen al usuario autenticado a `/app`; verificación/restablecimiento permiten completar enlaces públicos.

Google Sign-In implementado con GIS oficial: initialize + renderButton, callback credential enviada como `idToken` a `/api/v1/usuarios/login/google`, misma sesión Pinia y `/me`. Requiere `VITE_GOOGLE_CLIENT_ID`, origen JavaScript autorizado y audience backend compatible. Sin Client ID, Google indica configuración pendiente y login local sigue operativo. Sin Client Secret ni dependencias nuevas.

Se reutiliza AuthLayout con identidad FitTrack, logo, Preferencias, ES/EN y claro/oscuro/sistema. No se implementaron módulos deportivos. La configuración de correo requiere `FITTRACK_APP_BASE_URL=http://localhost:5173` para abrir Vue y SMTP funcional; no se modificó el backend.

La validación manual real de email y Google F2 permanece pendiente; no sustituye ni amplía la validación manual F1/F1.1 documentada arriba. Se mantiene la limitación XSS del refresh en sessionStorage, la posibilidad de fallos de entrega SMTP y el cooldown visual fijo al valor backend predeterminado. Detalles de contratos, configuración, pruebas y checklist manual en `fittrack-frontend/README.md`.

Resultados automáticos finales F2: **37 pruebas aprobadas en 4 archivos**, lint sin errores ni advertencias, typecheck y build correctos. `git diff --check` correcto; backend, ML y migraciones V1–V9 intactos, sin V10 ni secretos añadidos. `node_modules`, `dist` y `.env` real permanecen ignorados. No se realizó commit ni push.


## Ajuste urgente de política de contraseñas — 9 de noviembre de 2026

Se sustituyó la política anterior sin composición por una política compartida de registro y restablecimiento: 15–128 caracteres, mayúscula, minúscula, número y especial. Backend sigue siendo autoridad mediante PasswordBlocklistService, con blocklist y NFC conservados. Especial significa puntuación o símbolo (P/S), incluidos símbolos internacionales y emojis; espacios, marcas combinantes y controles no satisfacen ese requisito. La interfaz ES/EN muestra requisitos y mensajes específicos sin terminología técnica. Login y credenciales existentes no adoptan la nueva composición.

No se cambian Google, SMTP, estructura de sesión, refresh, base de datos, migraciones ni ML. No se crea V10. La validación manual de esta política sigue pendiente.

Verificación del ajuste: 87 pruebas backend pertinentes aprobadas y suite completa con 221 pruebas aprobadas (sin fallos, errores ni omisiones); frontend con 48 pruebas aprobadas, lint sin errores ni advertencias, typecheck y build correctos. `git diff --check` correcto. Sin commit ni push.

## Checkpoint web F3.2, entrenamiento y experiencia autenticada — 10 de noviembre de 2026

Etapa web validada antes de la integración real de IA. Se conserva autenticación/perfil y se añaden catálogo de 48 ejercicios ES/EN, búsqueda y filtros, ejercicios personalizados privados y 17 iconos SVG reutilizables. Imagen local opcional JPG/PNG/WebP (5 MiB y 16 megapíxeles) con propiedad, reemplazo y recuperación explícita ante fallo. Referencias técnicas HTTPS de tipo IMAGEN/GIF/VIDEO se abren como enlaces seguros, sin embeds. Crear guarda metadata, sube imagen si corresponde, comprueba ID/referencia, abre detalle y muestra confirmación; los errores reciben foco sin perder datos ni duplicar ejercicios al reintentar una imagen.

Rutinas con orden de ejercicios y objetivos de series/repeticiones/descanso; plan semanal canónico Lunes–Domingo y un plan activo por usuario. Sesiones con snapshots, KG/LB o duración, sustitución antes del registro, dropsets, adicionales propios de sesión y estado pendiente de completar con duración congelada. Finalización e historial abren un resumen de lectura. Progreso usa datos propios reales, cuatro gráficas Chart.js con tablas accesibles y último entrenamiento.

Notificaciones reutiliza las tablas existentes de V4: lista paginada, contador y lectura propia individual/global, sin generar avisos ficticios. Sidebar desktop y navegación móvil comparten estado activo derivado solo de la ruta. Preferencias conserva ES/EN, light/dark/system y posicionamiento dentro del viewport. Inicio utiliza ilustraciones locales. La preparación de IA consulta objetivos reales y sigue sin conectar el modelo.

Migraciones nuevas de esta etapa: V12 catálogo/propiedad/equipamiento; V13 integridad de planes/sesiones y snapshots; V14 segmentos y series adicionales; V15 icono opcional; V16 ampliación del CHECK multimedia a VIDEO. V1–V11 permanecen intactas. V1–V16 se validan tanto en instalación limpia como en actualizaciones específicas; las migraciones se aplican mediante Flyway al iniciar el backend actualizado, sin reescribir su historia.

Verificación del checkpoint: 324 pruebas backend aprobadas, cero fallos/errores/omisiones, con PostgreSQL local en esquemas desechables y Chrome; 223 frontend aprobadas. Lint sin advertencias, typecheck, build y diff-check correctos. Las pruebas reales incluyen seis configuraciones desktop/móvil con idiomas/temas, aislamiento, guardado sin/con imagen, errores y recuperación. Para repetir toda la cobertura backend se habilitan FITTRACK_TEST_DB_URL y FITTRACK_BROWSER_QA=true; las credenciales se leen del entorno. Las pruebas optativas requieren PostgreSQL, Node y Chrome, y usan puertos locales 18080–18083. Las evidencias y JWT temporales no se versionan.

Límites operativos: configurar FITTRACK_UPLOAD_DIR absoluto, escribible y persistente y respaldarlo junto a PostgreSQL. Crear y subir imagen siguen siendo dos peticiones con feedback de resultado parcial, no una transacción distribuida. Los vídeos son referencias externas. Queda revisión manual en la instalación de la usuaria antes de iniciar IA. Flutter, ML/dataset y documentación académica no cambian en este checkpoint.
