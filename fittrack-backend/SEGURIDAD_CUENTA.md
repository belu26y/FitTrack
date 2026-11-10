# Fase 4E: autenticación y verificación de correo

Este documento recoge controles de autenticación y las referencias históricas de la fase 4E.
La política vigente de contraseñas nuevas incluye composición obligatoria por decisión local del proyecto.
Esto no es una certificación ni una evaluación de conformidad formal completa.
La verificación de correo demuestra control de la dirección proporcionada. No es MFA ni un autenticador out-of-band.

## Referencias y atribución

Referencias consultadas el 9 de noviembre de 2026:

- [NIST SP 800-63B-4, final, julio de 2025](https://csrc.nist.gov/pubs/sp/800/63/b/4/final).
  [Secciones 3.1.1 y 3.2.2](https://pages.nist.gov/800-63-4/sp800-63b/authenticators/).
- [OWASP Authentication Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html).
- [OWASP Password Storage Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Password_Storage_Cheat_Sheet.html).
- [OWASP Forgot Password Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Forgot_Password_Cheat_Sheet.html),
  solamente para principios de tokens temporales y respuestas genéricas; no se implementa recuperación.
- [Spring Security: Argon2PasswordEncoder](https://github.com/spring-projects/spring-security/blob/7.1.x/crypto/src/main/java/org/springframework/security/crypto/argon2/Argon2PasswordEncoder.java).
- [Bouncy Castle Java, versión estable 1.86](https://www.bouncycastle.org/download/bouncy-castle-java/).

### Controles normativos NIST aplicables

La referencia histórica para contraseña como factor único contempla mínimo 15 caracteres y ausencia de composición obligatoria; la política local actual añade composición, por lo que no se afirma alineación con ese punto. Se mantienen
comparación contra blocklist del valor completo; comprobación completa sin truncamiento; protección contra intentos repetidos.
Se admiten Unicode y espacios, contando code points. Se evita la rotación periódica arbitraria y las preguntas de seguridad.
El máximo admitido supera 64 caracteres. NFC corresponde a una recomendación de normalización, aplicada consistentemente aquí.

NIST fija 100 como límite superior de fallos consecutivos y permite umbrales inferiores. También describe deshabilitación
y revinculación del autenticador al alcanzar su límite. El bloqueo temporal de este prototipo no implementa ese ciclo completo:
se usa la política local solicitada de 10 fallos y 15 minutos. No se afirma conformidad formal con todo ese ciclo.

### Recomendaciones OWASP aplicadas

Argon2id para nuevos hashes; BCrypt únicamente para compatibilidad heredada. Se utiliza la configuración mínima recomendada
de 19 MiB, 2 iteraciones y paralelismo 1. Tokens aleatorios con expiración y uso único; almacenamiento seguro de sus hashes;
respuestas genéricas y verificación dummy para correos desconocidos.

### Decisiones locales FitTrack

| Control | Valor predeterminado | Configuración |
|---|---|---|
| Longitud de nuevas contraseñas | 15–128 code points, después de NFC | Código de política |
| Composición de contraseñas nuevas | Mayúscula (Lu), minúscula (Ll), dígito decimal (Nd) y puntuación/símbolo (P/S) | Código de política |
| Fallos por cuenta | 10 | `FITTRACK_LOGIN_MAX_FAILURES` |
| Bloqueo temporal | 15 minutos | `FITTRACK_LOGIN_LOCK_DURATION` |
| Token de correo | 24 horas | `FITTRACK_EMAIL_TOKEN_DURATION` |
| Cooldown de reenvío | 60 segundos | `FITTRACK_EMAIL_RESEND_COOLDOWN` |

El umbral configurable admite 1–100; las duraciones deben ser positivas. Estos valores exactos son políticas locales,
no mandatos universales NIST u OWASP.

## Contraseñas y migración

Registro y login aplican NFC, sin trim ni cambios de mayúsculas. Se aceptan letras, símbolos, puntuación y espacios,
con requisitos de composición solo para contraseñas nuevas: 15–128 puntos de código, mayúscula (Lu), minúscula (Ll), dígito decimal (Nd) y puntuación o símbolo (P/S). Espacios, marcas combinantes y controles no satisfacen el requisito especial. El login conserva compatibilidad con contraseñas existentes sin estas categorías. Caracteres suplementarios pueden ocupar dos unidades UTF-16 por punto de código.
Login no exige el mínimo nuevo a cuentas heredadas, para conservar sus contraseñas existentes.

`PasswordBlocklistService` carga `password-blocklist.txt`, lista local versionada y original de FitTrack.
Contiene ejemplos comunes, secuencias y valores contextuales completos, incluidas algunas variantes triviales.
No contiene un corpus exhaustivo de credenciales comprometidas ni consulta servicios externos.
La comparación es exacta tras NFC: no busca substrings y no transforma la contraseña a lowercase.
La lista debe revisarse y ampliarse antes de producción. Puede reemplazarse su fuente detrás del mismo servicio.

Spring Security genera salt aleatorio de 16 bytes y hash de 32 bytes. El formato PHC contiene algoritmo, versión,
parámetros y salt: `$argon2id$v=19$m=19456,t=2,p=1$…$…`. El argumento `memory` se entrega a `withMemoryAsKB`:
19456 bloques de 1024 bytes son 19 MiB, no 19 bytes ni 19 MiB expresados como bytes.
`contrasena_hash VARCHAR(255)` ya permite el formato; no se amplía la columna.
Bouncy Castle 1.86 proporciona la implementación requerida por Spring Security, sin añadir una cadena de filtros.

Se reconocen hashes BCrypt sin prefijo de delegación, `$2a$`, `$2b$` y `$2y$`, usando el encoder anterior.
Solo tras comprobar contraseña, estado, rol, correo verificado y ausencia de bloqueo se genera un nuevo Argon2id.
El cambio se confirma junto con la sesión. Una contraseña incorrecta o una cuenta no verificada no migra el hash.
Nunca se calcula Argon2 sobre el hash BCrypt ni se convierte un hash sin conocer la contraseña presentada.
Entradas BCrypt mayores de 72 bytes se rechazan, sin comparar un prefijo; este límite no se aplica a nuevas cuentas Argon2id.
El legado fue registrado sin NFC: una contraseña histórica almacenada en forma no NFC requiere una decisión específica de
compatibilidad futura; no se añade una segunda comparación sin normalización. El usuario de prueba no se modifica manualmente.

## V7 y concurrencia

Única migración nueva: `V7__seguridad_cuenta_y_verificacion_correo.sql`. V1–V6 no se editan.

- `usuarios`: `intentos_login_fallidos INTEGER NOT NULL DEFAULT 0`, `ultimo_intento_login_fallido TIMESTAMPTZ`,
  `bloqueado_hasta TIMESTAMPTZ`; CHECK de contador no negativo.
- Índice único sobre `LOWER(correo)` para unicidad case-insensitive, incluso ante escrituras concurrentes.
  El UNIQUE anterior queda por compatibilidad. Revisar duplicados históricos antes de aplicar: V7 no borra ni corrige usuarios.
- `tokens_verificacion_correo`: `id_token BIGSERIAL` PK, `id_usuario BIGINT` FK con `ON DELETE CASCADE`,
  `token_hash VARCHAR(64) NOT NULL UNIQUE`, `fecha_creacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP`,
  `fecha_expiracion TIMESTAMPTZ NOT NULL`, `fecha_utilizacion` y `fecha_invalidacion` nullable.
  CHECK `fecha_expiracion > fecha_creacion`; índice por usuario. UNIQUE ya indexa el hash.

Login y reenvío obtienen un bloqueo pesimista de la fila del usuario. Verificación primero consulta solamente el correo
asociado al hash y después bloquea el usuario, antes de cargar las entidades de token. Esto evita leer un token administrado
obsoleto antes de esperar el bloqueo y serializa consumo, reenvío y login por cuenta.
El consumo y `correo_verificado=true` se confirman atómicamente.

El fallo de contraseña actualiza contador y última fecha; al llegar al umbral asigna el bloqueo temporal.
Los errores controlados de login no revierten esos cambios. Al expirar el bloqueo se inicia una nueva ventana de intentos.
Un login permitido reinicia contador y bloqueo; conserva la fecha histórica del último fallo.
El estado administrativo `BLOQUEADO` nunca se usa para throttling.
Durante el bloqueo se realiza una comprobación dummy y se devuelve el mismo 401 genérico.

## API

| Endpoint POST | Entrada | Resultado |
|---|---|---|
| `/api/v1/usuarios/registro` | `correo`, `contrasena` | 201, cuenta ACTIVA, rol USUARIO, correo sin verificar |
| `/api/v1/usuarios/verificar-correo` | `token` | 200 válido; 400 inválido, vencido, utilizado o invalidado |
| `/api/v1/usuarios/reenviar-verificacion` | `correo` | 200 con mensaje genérico |
| `/api/v1/usuarios/login` | `correo`, `contrasena`, `dispositivo` opcional | Tokens solo si todos los controles permiten login |

Correo obligatorio, trim, lowercase con `Locale.ROOT`, formato email y máximo 150 caracteres.
La sintaxis válida no prueba propiedad de la dirección.

Credenciales incorrectas o usuario inexistente: 401, `Credenciales inválidas.`
Correo no verificado con credenciales correctas: 403, `Debes verificar tu correo electrónico antes de iniciar sesión.`
No se emiten JWT, refresh ni sesión en ese caso. Estado o rol no disponibles mantienen el 403 previo.
No se revelan intentos restantes. El registro conserva su respuesta previa de duplicado 409;
por ello no se afirma prevención completa de enumeración en todos los endpoints.

Reenvío devuelve siempre: `Si existe una cuenta pendiente de verificación para ese correo, se enviará un nuevo mensaje.`
Si está pendiente y pasó el cooldown, invalida tokens todavía activos y genera uno nuevo.
Una cuenta ya verificada o inexistente no recibe mensajes. Un fallo SMTP no evita el cooldown.

Los tokens tienen 256 bits aleatorios de `SecureRandom`, Base64 URL-safe sin padding (43 caracteres).
Se guarda únicamente SHA-256 hexadecimal minúsculo (64 caracteres). SHA-256 se usa para estos tokens aleatorios,
nunca para almacenar contraseñas. No se imprimen contraseñas, hashes, JWT, refresh ni enlaces con token.

## SMTP y enlace

Configurar externamente, sin guardar secretos en el repositorio:

```text
FITTRACK_MAIL_HOST
FITTRACK_MAIL_PORT
FITTRACK_MAIL_USERNAME
FITTRACK_MAIL_PASSWORD
FITTRACK_MAIL_FROM
FITTRACK_APP_BASE_URL
```

`FITTRACK_APP_BASE_URL` debe apuntar al origen del backend que sirve la página de verificación.
HTTPS es obligatorio fuera de localhost/loopback. No se aceptan credenciales, query ni fragmentos en la base URL.
Host, puerto, credenciales, remitente y URL se suministran por entorno, sin valores de despliegue incrustados.
Configurar explícitamente el puerto requerido por el proveedor.
Autenticación y STARTTLS están activados por defecto, y STARTTLS es obligatorio cuando está activado.
`FITTRACK_MAIL_AUTH` y `FITTRACK_MAIL_STARTTLS` permiten ajustar un SMTP local según su configuración.
Los timeouts de conexión, lectura y escritura son 5 segundos.

`CorreoService` es mockeable; `SmtpCorreoService` usa el soporte oficial de Spring Boot.
El mensaje incluye creación de cuenta, enlace, instante de expiración UTC e indicación de ignorarlo si no pidió la cuenta.
No envía contraseñas ni tokens de sesión.

El enlace apunta a `/verificar-correo.html#token=…`. La página estática mínima incluida en el backend extrae el fragmento,
limpia la URL y espera confirmación con botón antes de enviar POST. Así, un GET de un escáner no consume el token.
No incorpora Vue ni Flutter, servicios externos, imágenes remotas ni analítica.
El fragmento no llega al servidor en GET; la página fija `no-referrer` y una CSP restrictiva.

Se publica un evento en memoria dentro de la transacción. El listener `AFTER_COMMIT` solicita envío únicamente
después de confirmar cuenta y token; SMTP no mantiene una transacción PostgreSQL activa esperando la red.
Spring puede conservar recursos asociados hasta completar el callback. El envío es síncrono y puede alargar la respuesta HTTP.
Si SMTP falla, cuenta y hash permanecen, correo sigue sin verificar y se permite reenvío.
No se registra la excepción SMTP porque podría contener el cuerpo o enlace.
Sin broker ni outbox durable: si el proceso cae después del commit y antes del envío, el usuario debe reenviar.

## Validación y límites

Ejecutar desde `fittrack-backend`:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Microsoft\jdk-21.0.13.21-hotspot'
.\mvnw.cmd test
.\mvnw.cmd package
node src/test/js/verificar-correo.test.cjs
```

Las pruebas usan repositorios y `CorreoService` simulados. Las pruebas del adaptador SMTP simulan `JavaMailSender`.
No envían correo real, no aplican migraciones y no utilizan una BD sustituta como prueba de compatibilidad PostgreSQL.
Se cubren límites Unicode, NFC, espacios, blocklist completa, Argon2id, BCrypt y migración, throttling, consumo,
expiración, invalidación, reenvío, cooldown, respuestas genéricas, fallo SMTP y logs controlados sin secretos.

Validación real pendiente, manual y controlada:

1. Revisar V7 y posibles duplicados con `SELECT lower(correo), count(*) FROM usuarios GROUP BY lower(correo) HAVING count(*) > 1;`.
2. Aplicar con Flyway y comprobar Hibernate `ddl-auto=validate`; no usar Hibernate para crear esquema.
3. Configurar SMTP temporal y URL correcta; registrar una dirección real, comprobar recepción y confirmar en el enlace.
4. Comprobar `correo_verificado` false/true y `fecha_utilizacion`; segundo uso debe fallar.
5. Probar login, blocklist, throttling y migración BCrypt después de verificar el correo del usuario heredado.
6. Comprobar concurrencia real en PostgreSQL con dos consumos/reenvíos y persistencia de contadores tras HTTP 401.

Pendientes de despliegue: ampliar blocklist, medir coste Argon2id y capacidad bajo carga, protección global contra abuso,
mitigación adicional de diferencias temporales en BCrypt heredado y reenvío SMTP, TLS y configuración segura del proxy.
No habilitar logs de cuerpos HTTP, debug SMTP ni parámetros SQL sensibles en producción.
Pepper/operación con clave separada solo como futura defensa en profundidad con vault/HSM real.
No se implementan MFA, OTP de login, recuperación, cambio de contraseña, CAPTCHA, filtros JWT,
SecurityFilterChain, refresh endpoint, logout, `@PreAuthorize`, protección ML ni clientes Vue/Flutter.
`fittrack-ml` queda intacto. No se realizan commits ni operaciones contra usuarios reales.

## Inventario de entrega

Archivos creados, relativos a `fittrack-backend`:

- `src/main/java/com/fittrack/backend/usuarios/PasswordBlocklistService.java`
- `src/main/java/com/fittrack/backend/usuarios/CorreoService.java`
- `src/main/java/com/fittrack/backend/usuarios/SmtpCorreoService.java`
- `src/main/java/com/fittrack/backend/usuarios/TokenVerificacionCorreo.java`
- `src/main/java/com/fittrack/backend/usuarios/TokenVerificacionCorreoRepository.java`
- `src/main/java/com/fittrack/backend/usuarios/VerificacionCorreoService.java`
- `src/main/java/com/fittrack/backend/usuarios/VerificacionRequest.java`
- `src/main/java/com/fittrack/backend/usuarios/ReenvioRequest.java`
- `src/main/resources/db/migration/V7__seguridad_cuenta_y_verificacion_correo.sql`
- `src/main/resources/password-blocklist.txt`
- `src/main/resources/static/verificar-correo.html`
- `src/main/resources/static/verificar-correo.js`
- `src/test/java/com/fittrack/backend/usuarios/SeguridadCuentaTests.java`
- `src/test/java/com/fittrack/backend/usuarios/VerificacionCorreoTests.java`
- `src/test/java/com/fittrack/backend/usuarios/SmtpCorreoTests.java`
- `src/test/js/verificar-correo.test.cjs`
- `SEGURIDAD_CUENTA.md`

Archivos modificados:

- `pom.xml` y `src/main/resources/application.properties`.
- En `src/main/java/com/fittrack/backend/usuarios/`: `PasswordConfig.java`, `RegistroRequest.java`,
  `LoginRequest.java`, `Usuario.java`, `UsuarioRepository.java`, `UsuarioService.java`, `UsuarioController.java`, `LoginService.java`.
- `src/test/java/com/fittrack/backend/usuarios/RegistroTests.java` y `LoginTests.java`.
- `src/test/java/com/fittrack/backend/FitTrackBackendApplicationTests.java`.
- `REGISTRO.md` y `LOGIN.md`: aviso de documento histórico, con enlace a esta fase.

Resultado de validación automática: **107 pruebas Java, cero fallos, cero errores, cero omitidas**;
`test` y `package`: **BUILD SUCCESS**, Java 21. Además, **4 casos JavaScript aprobados** mediante Node,
sin dependencias adicionales. Se comprueban confirmación explícita del enlace, éxito, rechazo y fallo de red.
Las pruebas transaccionales con Spring comprueban envío tras commit, ausencia de envío al hacer rollback,
commit del fallo de login y rollback ante fallo de persistencia de sesión. Su gestor simulado no sustituye PostgreSQL real.
Las 50 pruebas previas se conservaron, ajustando las expectativas sustituidas por esta fase; se agregaron 57 casos Java.
Los logs de ejecución quedan en `target/fase4e-test.log` y `target/fase4e-package.log`.
Se compararon hashes SHA-256 contra la captura previa de V1–V6 y archivos de `fittrack-ml`, sin diferencias.
