# Seguridad Bearer y CORS — fase 4I

Fase 4I completada: implementación, pruebas automatizadas, empaquetado y validación manual real del flujo Bearer/CORS el 9 de noviembre de 2026. Entorno: Spring Boot 4.1.2, Java 21 y PostgreSQL 18.6. Flyway V1–V9 intactas, sin V10; `fittrack-ml` intacto. Sin cambios de esquema ni del contrato de emisión JWT.

## Arquitectura

`SecurityFilterChain` integra CORS antes de autenticación y un `BearerFilter` (`OncePerRequestFilter`) antes de `UsernamePasswordAuthenticationFilter`. El filtro se crea dentro de la cadena para evitar registro servlet duplicado. `AccessService` valida mediante `TokenService` y consulta el usuario por ID dentro de una transacción de lectura, incluyendo el rol lazy.

Se mantiene HS256, el secreto configurado y duración de 900 segundos. Claims existentes obligatorios: `sub` (ID positivo), `correo`, `rol`, `iat`, `exp`, `jti`. Se comprueban firma, algoritmo HS256 exclusivo, estructura, expiración sin tolerancia adicional, emisión no futura y duración exacta. No se incorporan claims nuevos ni otro sistema JWT.

La cuenta debe existir, estar ACTIVA, tener correo verificado y rol activo con nombre; no debe estar temporalmente bloqueada. Correo y rol deben coincidir con los claims. Cambiar cualquiera de esos datos puede hacer que un access anterior deje de aceptarse. El principal inmutable es `LoginResponse.UsuarioResumen`; no contiene una entidad JPA, credenciales ni tokens. Authority: `ROLE_` + nombre actual del rol.

STATELESS, sin persistencia de contexto en HttpSession ni request cache. Form login, Basic y logout de Spring deshabilitados. Se excluye el usuario automático de Boot. CSRF deshabilitado porque las credenciales se envían explícitamente mediante Bearer o refresh JSON, sin cookies de autenticación.

## Allowlist pública exacta

| Método | Ruta |
| --- | --- |
| POST | `/api/v1/usuarios/registro` |
| POST | `/api/v1/usuarios/login` |
| POST | `/api/v1/usuarios/login/google` |
| POST | `/api/v1/usuarios/verificar-correo` |
| POST | `/api/v1/usuarios/reenviar-verificacion` |
| POST | `/api/v1/usuarios/contrasena/recuperacion/solicitar` |
| POST | `/api/v1/usuarios/contrasena/recuperacion/restablecer` |
| POST | `/api/v1/usuarios/token/refresh` |
| POST | `/api/v1/usuarios/logout` |
| GET | `/verificar-correo.html` |
| GET | `/verificar-correo.js` |
| OPTIONS | `/**` (CORS sigue validando origen, método y headers del preflight) |

Todo lo demás requiere autenticación, incluidos `GET /api/v1/usuarios/me`, `GET /api/v1/ml/salud` y `POST /api/v1/ml/rutinas/generar`. Salud de ML se protege por mínimo privilegio: es un proxy al servicio interno y no existe un requisito de monitorización pública. No se permite `/api/v1/usuarios/**` de forma amplia.

Un Authorization presente pero inválido se rechaza incluso en rutas públicas; sin Authorization estas rutas conservan sus contratos. No se aceptan headers múltiples, Basic, Bearer vacío ni cadenas malformadas. El esquema Bearer admite mayúsculas/minúsculas.

## Errores y /me

Los errores de la cadena usan `application/problem+json`, `Cache-Control: no-store`, sin detalles de excepciones. 401: `Autenticación requerida.` y `WWW-Authenticate: Bearer`. 403 para denegación de permisos autenticada: `Acceso denegado.` Los rechazos CORS los gestiona Spring sin autorizar el origen. Los errores de negocio de los controllers conservan sus contratos.

`GET /api/v1/usuarios/me` requiere `Authorization: Bearer <access-token>`. Identidad exclusivamente del principal autenticado, sin parámetros del cliente. Devuelve 200 y `Cache-Control: no-store` reutilizando el DTO de login:

```json
{"idUsuario":7,"correo":"persona@ejemplo.com","rol":"USUARIO"}
```

Solo esos tres campos; estado y verificación se validan para autenticar pero no amplían el DTO. Sin tokens, sesiones, hashes ni subjects federados.

## CORS

`FITTRACK_CORS_ALLOWED_ORIGINS`, lista separada por comas de orígenes HTTP(S) explícitos sin ruta ni barra final. Por defecto `http://localhost:5173`. Comodines, listas vacías y valores que no sean orígenes se rechazan al arrancar.

Métodos: GET, POST, PUT, PATCH, DELETE, OPTIONS. Headers: Authorization, Content-Type, Accept. `allowCredentials=false`. Integración mediante `UrlBasedCorsConfigurationSource`; sin headers manuales en controllers. El preflight permitido no necesita JWT. Un origen ajeno no recibe `Access-Control-Allow-Origin`. CORS no sustituye autenticación y no limita clientes fuera del navegador.

## Verificación y límites

Resultado automatizado: `.\mvnw.cmd test`, 201 pruebas Java aprobadas, 0 fallos, 0 errores y 0 omitidas; Node, 1 prueba con 4 casos aprobados. Tras detener el backend local que bloqueaba el JAR, `.\mvnw.cmd package` finalizó con BUILD SUCCESS, ejecutó 201 pruebas sin fallos, errores ni omisiones y generó correctamente el JAR ejecutable `target/fittrack-backend-0.0.1-SNAPSHOT.jar`. Este cierre documental no vuelve a ejecutar las suites.

Las pruebas nuevas atraviesan la cadena real de Spring Security y el parser criptográfico real con repositorio simulado. Verifican identidad, 401, 403, authorities, JWT inválidos/expirados, claims obligatorios, estado actual, endpoints públicos, CORS y ausencia de sesión. Las suites anteriores mantienen cobertura de registro, login local/Google, correo, recuperación, refresh rotation y logout. No equivalen a E2E contra PostgreSQL, SMTP y Google reales.

Logout y recuperación no invalidan instantáneamente access JWT ya emitidos: pueden seguir aceptándose hasta sus 15 minutos. No existe blacklist. Logout-all permanece diferido y no se implementa. Las reglas granulares por rol se añadirán con los futuros módulos; el 403 se prueba con una ruta exclusiva de tests, sin agregar endpoints de producción.

## Validación manual E2E real — 9 de noviembre de 2026

Resultados proporcionados por el responsable del proyecto, obtenidos contra el backend Spring Boot real. Se utilizó la sesión controlada `id_sesion = 5`, `id_usuario = 2`, dispositivo `PowerShell - control Bearer 4I`, con `fecha_creacion = 2026-11-09 16:41:25.343291-04` y `fecha_expiracion = 2026-12-09 16:41:25.343291-04`. No se incluyen credenciales, tokens ni hashes reales.

| Comprobación | Resultado real |
| --- | --- |
| `POST /api/v1/usuarios/token/refresh`, sin access JWT | Se recibieron access token de 900 segundos y refresh token de 43 caracteres; el endpoint continúa público tras incorporar Spring Security. |
| `GET /api/v1/usuarios/me`, con Bearer válido | HTTP 200; `idUsuario = 2`, correo presente, `rol = USUARIO`, `Cache-Control: no-store`. Identidad procedente del contexto autenticado, no de parámetros del cliente. |
| `/me` sin Bearer | HTTP 401; acceso rechazado. |
| `/me` con Bearer malformado que no era un JWT válido | HTTP 401; acceso rechazado sin exponer detalles internos. |
| Preflight desde `http://localhost:5173`, método solicitado GET, headers Authorization y Content-Type | HTTP 200; `Access-Control-Allow-Origin: http://localhost:5173`; métodos permitidos `GET,POST,PUT,PATCH,DELETE,OPTIONS`. |
| Preflight desde `http://evil.example` | HTTP 403; el origen no autorizado no obtuvo permiso CORS. |

Flujo comprobado: refresh público → access JWT válido → Bearer válido → `/me` 200 → identidad autenticada correcta → Bearer ausente 401 → Bearer inválido 401 → CORS localhost:5173 permitido → origen no autorizado rechazado 403.

El alcance manual de esta fase es autenticación Bearer, protección general y los preflight descritos. No se declara una nueva validación manual de login local/Google, correo, recuperación, logout, expiración, autorización granular ni integración Vue/Vite en navegador. Tampoco se valida toda la lógica funcional futura del sistema. Logout-all público continúa diferido aunque ya existe identidad Bearer confiable; los permisos granulares se incorporarán cuando existan sus módulos. Se mantienen las limitaciones de access JWT sin revocación inmediata ni blacklist descritas arriba.

Referencia de integración: [Spring Security CORS](https://docs.spring.io/spring-security/reference/7.0/servlet/integrations/cors.html).
