# Fase 4F: inicio de sesión Google mediante OpenID Connect

## Contrato y confianza

Google Identity Services utiliza OpenID Connect. Su ID Token es una afirmación de identidad firmada por Google,
dirigida a un cliente concreto y con expiración. Vue y Flutter obtendrán este token con sus SDK oficiales.
El backend debe verificarlo antes de usar cualquier claim: recibir un payload decodificado, correo o identificador
enviado libremente no demuestra identidad.

`POST /api/v1/usuarios/login/google`, Content-Type `application/json`:

```json
{"idToken":"<Google ID Token>","dispositivo":"navegador"}
```

`idToken` es obligatorio y no vacío. `dispositivo` es opcional, se recorta y admite hasta 150 caracteres.
Los campos desconocidos se rechazan con 400, incluidos correo, nombre, subject, rol y estado.
El DTO tiene `toString()` protegido. No habilitar logs de cuerpos HTTP, parámetros SQL sensibles ni depuración
de autenticación que capture credenciales. El token original solo llega al verificador; no entra en entidades,
sesiones, respuestas ni claims FitTrack, y las excepciones de verificación no se propagan ni registran.

## Verificador y configuración

Dependencia oficial estable: `com.google.api-client:google-api-client:2.9.2`.
`GoogleIdTokenVerifier` verifica firma RSA con claves públicas Google, issuer, audience y tiempos.
Se aceptan los issuer oficiales `accounts.google.com` y `https://accounts.google.com`.
Se configura tolerancia temporal cero: el servidor necesita reloj sincronizado. Un token expirado se rechaza.
Las claves se obtienen y cachean mediante la biblioteca; no se implementa criptografía manual.
No se utiliza `tokeninfo` en producción ni en las pruebas.

```powershell
$env:FITTRACK_GOOGLE_CLIENT_IDS = '<client-id-web>,<client-id-movil>'
```

La propiedad `fittrack.auth.google-client-ids` recibe la lista separada por comas, elimina espacios y entradas vacías.
Solo se aceptan audiences de esta allowlist; si `aud` es una lista, todas sus entradas deben estar autorizadas.
Sin configuración, Google rechaza autenticaciones con 401 sin consultar Google. El login local sigue disponible.
No se necesita client secret. Los client IDs reales se configurarán manualmente después de esta fase.

El adaptador devuelve únicamente `GoogleIdentityClaims`: subject, email, emailVerified y hostedDomain.
El servicio exige subject no vacío de hasta 255 caracteres, correo válido de hasta 150, y `email_verified=true`.
Firma, issuer, audience o tiempos inválidos producen 401 con `No fue posible autenticar con Google.`.
Los errores criptográficos y el token original nunca forman parte del error público.

## Identidad y cuentas

La búsqueda inicial utiliza exclusivamente `(GOOGLE, sub)`. `sub` es el identificador estable de la cuenta Google.
El email puede cambiar y no se usa como clave federada. Una identidad existente conserva `usuarios.correo` aunque
Google cambie el correo observado. Se actualizan `correo_proveedor`, `email_verificado_proveedor` y `ultimo_login`.
Usuario debe estar ACTIVO y tener rol activo; INACTIVO, BLOQUEADO o rol ausente/inactivo producen 403.
El bloqueo temporal por intentos de contraseña pertenece al método local y no altera esta autenticación federada.

Sin identidad previa y sin correo FitTrack coincidente, se crea usuario ACTIVO con rol fijo USUARIO.
Ningún claim Google determina rol FitTrack. `contrasena_hash=NULL` significa que no existe credencial local.
No se generan contraseñas, hashes ficticios ni marcadores especiales.

Reglas para `usuarios.correo_verificado` al crear la cuenta:

| Correo firmado y verificado por Google | Valor FitTrack | Login Google |
|---|---|---|
| Gmail, sufijo `@gmail.com` | true | Permitido |
| Workspace, `hd` presente y no vacío | true | Permitido |
| Proveedor externo sin `hd` | false | Permitido |

En el último caso Google autentica su cuenta mediante `sub`, pero no garantiza control actual del buzón externo.
`correo_verificado` continúa controlando el uso del correo en login local y futuros flujos de recuperación.
No condiciona la validez de la identidad federada. `email_verified` no significa MFA ni segundo factor.
No se cambia automáticamente este atributo en cuentas previamente vinculadas.

Sin identidad previa, cualquier correo coincidente con una cuenta FitTrack produce 409 y código
`VINCULACION_REQUERIDA`: `Ya existe una cuenta FitTrack con este correo. Inicia sesión con tu método actual para vincular Google.`
No se crea usuario, vínculo ni sesión; no se modifica contraseña ni verificación. La vinculación explícita queda pendiente.

El login local usa comprobación dummy cuando el hash es NULL y devuelve 401 `Credenciales inválidas.`.
No revela el método de autenticación. Conserva throttling local persistente y compatibilidad Argon2id/BCrypt.
Google no consulta ni incrementa ni reinicia `intentos_login_fallidos`.

## V8 y transacciones

Única migración nueva: `V8__identidades_federadas_google.sql`. V1–V7 no se editan.

1. Quita NOT NULL de `usuarios.contrasena_hash`, conservando tipo y datos existentes.
2. Crea `identidades_federadas` con:
   - `id_identidad BIGSERIAL PRIMARY KEY`.
   - `id_usuario BIGINT NOT NULL`, FK a usuarios con ON DELETE CASCADE.
   - `proveedor VARCHAR(30) NOT NULL`, CHECK limitado a GOOGLE.
   - `subject_proveedor VARCHAR(255) NOT NULL`.
   - `correo_proveedor VARCHAR(150)` nullable, informativo.
   - `email_verificado_proveedor BOOLEAN NOT NULL DEFAULT FALSE`.
   - `fecha_vinculacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP`.
   - `ultimo_login TIMESTAMPTZ` nullable.
3. UNIQUE `(proveedor, subject_proveedor)` impide asociar un sub a más de una cuenta.
4. UNIQUE `(id_usuario, proveedor)` impide más de una identidad Google por usuario.

Solo existen los índices implícitos de PK y ambas UNIQUE. La UNIQUE que empieza en id_usuario también sirve
para localizar identidades del usuario; no se agrega índice redundante ni índice de correo.
Flyway conserva la propiedad del esquema y Hibernate mantiene `ddl-auto=validate`.

`GoogleLoginService.login` es una transacción con rollback en errores, incluyendo violaciones UNIQUE.
Usuario, identidad y sesión se confirman juntos. Se fuerza flush antes de devolver tokens.
Las restricciones de PostgreSQL resuelven carreras; no se continúa dentro de una transacción abortada.
SQLSTATE 23505 se convierte en 409 `CONFLICTO_IDENTIDAD`, solicitando reintento sin detalles SQL.
Una carrera entre dos primeras autenticaciones puede devolver este conflicto; el reintento encuentra el sub confirmado.
Otros errores de integridad devuelven 500 genérico. No se devuelve ningún token ante persistencia fallida.

## Sesiones propias

El ID Token Google no sustituye al JWT FitTrack. El método compartido `LoginService.crearSesion` utiliza
`TokenService` y `SesionUsuarioRepository` existentes: access JWT HS256 de 900 segundos y refresh aleatorio
de 32 bytes, con duración configurada existente de 30 días. Solo persiste SHA-256 del refresh.
Cada login genera sesión y tokens independientes. Respuesta 200 con el mismo `LoginResponse` local,
`Cache-Control: no-store` y `Pragma: no-cache`.
No se persiste, devuelve ni transforma el ID Token en refresh FitTrack.

## Pruebas y límites de evidencia

Los tests del flujo simulan `GoogleIdentityService` y repositorios. Los tests del adaptador firman tokens RSA
localmente y simulan la fuente de claves públicas; no hay llamadas a Google ni tokens reales.
Comprueban firma, expiración, issuer, audiencias, claims, colisiones, estado/rol, sesiones, hash NULL y respuestas seguras.
El gestor transaccional de prueba comprueba commit/rollback mediante el proxy Spring ante fallos de usuario,
identidad y sesión. No sustituye una prueba física de PostgreSQL.
Se comprueban ambas UNIQUE en SQL y mapeo JPA, y la traducción controlada de errores SQLSTATE.
La ejecución física de restricciones y concurrencia real sigue pendiente; no se usa H2 como prueba de compatibilidad.

Resultado de `test`: **150 pruebas Java**, cero fallos, errores u omitidas; **BUILD SUCCESS**.
Resultado de `package`: **BUILD SUCCESS**, con las mismas 150 pruebas aprobadas y JAR ejecutable generado usando Java 21.
Se conservan los 107 casos previos y se agregan 43. Además, **4 casos JavaScript aprobados**.
Los hashes SHA-256 de V1–V7 y los archivos de `fittrack-ml` coinciden con la captura anterior a los cambios.
Registro de validación: `target/fase4f-test.log` y `target/fase4f-package.log`.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Microsoft\jdk-21.0.13.21-hotspot'
.\mvnw.cmd test
.\mvnw.cmd package
node src/test/js/verificar-correo.test.cjs
```

No se implementan clientes Vue/Flutter, Google Cloud Console, vinculación/desvinculación, password reset,
recuperación, alta de contraseña local, refresh endpoint, logout, filtro JWT, SecurityFilterChain,
autorización por roles ni MFA. Esta autenticación no protege globalmente la API ni el módulo ML.
El token puede reutilizarse mientras sea válido: nonce/challenge y protección de login CSRF deberán definirse
con los clientes oficiales. Este endpoint JSON no es el receptor directo del POST `credential` de GIS.
Al integrar web, verificar origen/CSRF y asociar nonce al flujo según SDK y transporte elegidos.
Pendiente protección global contra abuso; Google no se mezcla con contadores de contraseña.

## Pasos manuales posteriores

1. Auditar V8, respaldar PostgreSQL y aplicarla manualmente mediante Flyway en entorno controlado.
2. Comprobar Hibernate validate, nulabilidad, FK/CHECK, ambas UNIQUE y concurrencia con transacciones reales.
3. Confirmar que V8 agrega una tabla funcional: 26 funcionales, 27 físicas contando historial Flyway.
4. Configurar clientes Google manualmente y `FITTRACK_GOOGLE_CLIENT_IDS`; no proporcionar secretos al código.
5. Probar con SDK oficial y HTTPS los casos Gmail, Workspace, externo, colisión y cuenta administrativa bloqueada.
6. Implementar en una fase posterior vinculación explícita tras autenticación y protección JWT global.

No se aplicó V8 a PostgreSQL, no se pidió contraseña de BD ni credenciales Google y no se hicieron commits.

## Inventario de archivos

Creados en `src/main/java/com/fittrack/backend/usuarios/`:
`ProveedorIdentidad.java`, `IdentidadFederada.java`, `IdentidadFederadaRepository.java`,
`GoogleIdentityClaims.java`, `GoogleIdentityService.java`, `GoogleIdTokenService.java`,
`GoogleLoginRequest.java`, `GoogleLoginService.java`, `GoogleLoginController.java`.

También creados: `src/main/resources/db/migration/V8__identidades_federadas_google.sql`,
`src/test/java/com/fittrack/backend/usuarios/GoogleLoginTests.java`,
`src/test/java/com/fittrack/backend/usuarios/GoogleIdTokenTests.java` y `LOGIN_GOOGLE.md`.

Modificados: `pom.xml`, `src/main/resources/application.properties`,
`src/main/java/com/fittrack/backend/usuarios/Usuario.java`,
`src/main/java/com/fittrack/backend/usuarios/LoginService.java`,
`src/test/java/com/fittrack/backend/FitTrackBackendApplicationTests.java`.

## Fuentes oficiales consultadas

- [Google Identity Services: verificación backend y autoridad del correo](https://developers.google.com/identity/gsi/web/guides/verify-google-id-token).
- [Google OpenID Connect](https://developers.google.com/identity/openid-connect/openid-connect).
- [Maven Central: google-api-client 2.9.2](https://central.sonatype.com/artifact/com.google.api-client/google-api-client/2.9.2).
- [Spring: transacciones declarativas](https://docs.spring.io/spring-framework/reference/data-access/transaction/declarative/annotations.html).

Las reglas de autoridad Gmail/Workspace y el uso de sub siguen la guía Google. La allowlist, rechazo de
vinculación automática y sesión FitTrack propia son decisiones de esta fase. La biblioteca realiza la verificación criptográfica.
