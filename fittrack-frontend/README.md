# FitTrack · Frontend F1 + F1.1 + F2

Base Vue 3 + TypeScript con Vite, Vue Router, Pinia y Vue I18n. Incluye autenticación local, flujos de correo y Google Sign-In configurable. No implementa módulos deportivos.

## Desarrollo

Requisitos: Node.js 22.12+ (o 24/26), pnpm 11 y backend local en http://localhost:8080.

```powershell
cd fittrack-frontend
pnpm install
Copy-Item .env.example .env
pnpm dev
```

Abrir http://localhost:5173. `strictPort` evita cambiar silenciosamente a un puerto que CORS no permita. `.env` está ignorado; `VITE_API_BASE_URL` es configuración pública, nunca un secreto.

```powershell
pnpm lint
pnpm typecheck
pnpm test
pnpm build
pnpm preview
```

`preview` utiliza otro puerto; configurar CORS antes de probarlo contra el backend. Al desplegar, el servidor debe redirigir rutas SPA desconocidas a index.html.

## Arquitectura

- `src/api/client.ts`: fetch JSON, Bearer opcional, timeout de 15 segundos y errores uniformes sin mostrar detalles internos.
- `src/types/auth.ts`: contratos reales de los DTO Java.
- `src/stores/auth.ts`: sesión, restauración, login, consulta `/me`, logout y peticiones autorizadas.
- `src/router/index.ts`: `/login` pública, `/app` protegida y fallback 404. El guard espera bootstrap compartido.
- `src/stores/preferences.ts`: tema claro/oscuro/sistema; escucha cambios del sistema.
- `src/i18n/`: textos ES/EN, detección del navegador y fallback español; actualiza `html.lang`.
- `src/components/common/`: controles compartidos accesibles.
- `src/views/`: login real y shell con módulos claramente próximos.
- `src/styles/main.css`: variables para ambos temas, responsive desde 320px, foco visible y movimiento reducido. Sin fuentes, imágenes ni servicios externos.
- `src/tests/`: Vitest con fetch simulado; no llama al backend real.

## Autenticación

Login envía `{ correo, contrasena, dispositivo }` a `POST /api/v1/usuarios/login`. La respuesta contiene `accessToken`, `refreshToken`, `tipoToken`, `accessExpiresInSeconds` y `usuario` (`idUsuario`, `correo`, `rol`). Después consulta `GET /api/v1/usuarios/me` con Bearer.

Access permanece en memoria Pinia. Solo refresh se escribe en sessionStorage (`fittrack.refresh`). Al recargar, bootstrap rota refresh mediante `POST /api/v1/usuarios/token/refresh` y consulta `/me`. Si falla, elimina credenciales. Las peticiones autorizadas comparten una renovación ante 401 y reintentan una sola vez; un segundo 401 elimina sesión. No hay temporizador de renovación: ocurre al recibir 401.

Logout espera una rotación pendiente para enviar el refresh vigente a `POST /api/v1/usuarios/logout`; elimina credenciales locales incluso con fallo de red. El watcher redirige cuando una sesión protegida deja de estar autenticada. No se guardan contraseñas ni se registran tokens. No se usan tokens en URLs.

**Limitación del prototipo:** sessionStorage es accesible desde JavaScript y un XSS podría robar el refresh. Migrar a cookies HttpOnly/BFF para reducir este riesgo. La pestaña conserva sesión al recargar; algunos navegadores pueden copiar sessionStorage al duplicar una pestaña o restaurar ventanas. Una copia de refresh puede ser invalidada por la rotación de la otra pestaña. Logout no invalida JWT ya emitidos hasta su expiración backend.

Tema e idioma son las únicas preferencias en localStorage. La preferencia de tema se aplica en el head antes de montar Vue para reducir flashes.

## Estado de cierre y verificaciones automáticas

Frontend F1 + F1.1 completados dentro del alcance de autenticación local, shell inicial y refinamiento visual. Se utiliza pnpm con Vue 3, TypeScript, Vite, Vue Router, Pinia, Vue I18n, ESLint y Vitest.

Resultados reales del cierre F1.1 y de la integración del logo: **14 pruebas aprobadas**, lint sin errores ni advertencias, typecheck correcto, build correcto y `git diff --check` correcto. Las pruebas unitarias usan red simulada. Estos resultados ya fueron obtenidos; no se volvieron a ejecutar para este cierre exclusivamente documental.

Backend, `fittrack-ml` y migraciones V1–V9 permanecieron intactos. No se detectaron secretos; `node_modules` y `dist` permanecen ignorados. No se realizó commit ni push.

## Validación manual real — 9 de noviembre de 2026

Resultados proporcionados por la responsable del proyecto, realizados en Chrome con Spring Boot real en `http://localhost:8080`, Vite real en `http://localhost:5173` y PostgreSQL real.

Cuenta local controlada, creada exclusivamente para pruebas del frontend: `id_usuario = 3`, correo `yara.frontend@fittrack.test`, estado `ACTIVO`, correo verificado para permitir la prueba. No se documentan contraseña ni tokens reales.

1. **Login real:** desde `/login` se enviaron las credenciales al backend Spring Boot, se recibieron las credenciales de sesión esperadas y se navegó automáticamente a `/app`. La shell mostró sesión activa, el correo de la cuenta controlada y rol `USUARIO`.
2. **Ruta protegida e identidad:** `/app` fue accesible después de autenticar; la identidad mostrada correspondió al usuario obtenido por el flujo Bearer + `GET /api/v1/usuarios/me`.
3. **Restauración:** una recarga fuerte con `Ctrl + F5` en `/app` mantuvo la ruta, la sesión autenticada, el correo y el rol. Se validó el flujo refresh en `sessionStorage` → `/api/v1/usuarios/token/refresh` → rotación de refresh → nuevo access JWT → `/api/v1/usuarios/me` → sesión restaurada.
4. **Logout real:** el botón Cerrar sesión devolvió a `/login` y eliminó la sesión local, el access en memoria y el refresh del frontend.
5. **Guard tras logout:** al intentar abrir manualmente `http://localhost:5173/app`, la aplicación redirigió a `/login`; la ruta no quedó accesible sin autenticación.
6. **Autocompletado de Chrome:** tras logout, Chrome volvió a mostrar correo y contraseña en el formulario. En incógnito los campos aparecieron vacíos, confirmando que correspondía al gestor/autocompletado del navegador, no a persistencia de contraseña implementada por FitTrack. La aplicación no guarda contraseñas ni access en localStorage; el refresh permanece únicamente en `sessionStorage`, y tema/idioma son preferencias no sensibles.
7. **Revisión visual realizada:** logo oficial, identidad violeta/azul, tema oscuro, composición hero + formulario, botón de Preferencias integrado, login web y shell autenticada renderizados correctamente.

Esta validación no declara pruebas manuales exhaustivas de responsive móvil/tablet, accesibilidad, tema claro/sistema, todos los cambios ES/EN, expiración/401, logout sin red ni 404.

## F1.1 · Identidad visual

La composición hero + formulario se conserva. Tokens light/dark explícitos en `src/styles/main.css`: fondos azul-negro en oscuro, blanco/lavanda en claro, violeta para CTA y selección, azul para detalles y bordes finos. El hero tiene una composición CSS de líneas y pistas deportivas sobre una superficie violeta oscura; no descarga imágenes ni fuentes.

`PreferencesControls.vue` integra un botón de sliders en el encabezado de la card de login y en la navegación de la shell. Abre un panel no modal con grupos de botones ES/EN y Claro/Oscuro/Sistema; estado `aria-pressed`, foco inicial dentro, cierre con Escape (devuelve foco), click exterior o al salir con Tab. Los botones son `type="button"`. No requiere dependencias nuevas.

### Logo oficial y fotografía opcional

`BrandLogo.vue` importa directamente el PNG oficial en `src/assets/brand/fittrack-logo.png`, usado en el header compartido (incluida la shell autenticada) y en el hero del login. Se corrigió la extensión duplicada `.png.png` sin alterar los bytes del asset. CSS conserva la proporción con altura automática y anchos responsive; el contenedor oscuro permite leer las letras blancas en ambos temas. No se aplican filtros, recortes ni cambios al logo.

El slot opcional para una fotografía autorizada es **`src/assets/brand/gym-background.webp`**. Tras reiniciar Vite se incorpora bajo el overlay oscuro/violeta. Hasta entonces se mantiene el fondo CSS.

La validación visual realizada se detalla arriba. Queda pendiente la revisión exhaustiva a 320px/tablet/escritorio y zoom 200%, popover dentro del viewport, navegación Tab/Shift+Tab/Escape, lector de pantalla y contraste, así como la revisión manual específica de tema claro/sistema e idiomas ES/EN.

## Limitaciones y alcance pendiente

- Refresh accesible a JavaScript mediante `sessionStorage`: una vulnerabilidad XSS podría comprometerlo. Es una decisión del prototipo hasta migrar a cookies HttpOnly/BFF u otra arquitectura equivalente.
- Google Sign-In está implementado en F2 y requiere Client ID, origen autorizado y configuración backend compatible. Su acceso real fue validado manualmente por la responsable del proyecto.
- Las interfaces de registro, verificación, reenvío y recuperación/restablecimiento se incorporan en F2; sus flujos reales fueron validados manualmente por la responsable del proyecto.
- Dashboard funcional, rutinas, entrenamientos, progreso, objetivos e IA no están implementados en frontend. La shell no presenta métricas inventadas.
- La validación responsive exhaustiva y la accesibilidad manual detallada siguen pendientes. La implementación incluye responsive, labels, foco visible y movimiento reducido; esto no equivale a una auditoría manual completa.


## F2 · Registro, correo, recuperación y Google

F2 amplía el bloque de autenticación manteniendo identidad F1.1, logo y sesión existentes. `AuthLayout.vue` reutiliza la composición hero + card en todas las vistas; `PasswordField.vue` reutiliza controles de contraseña nueva y `ResendVerification.vue` centraliza reenvío. Todas las vistas comparten Preferencias, ES/EN y temas claro/oscuro/sistema. No se incorporan dependencias.

### Rutas

| Ruta | Comportamiento |
| --- | --- |
| `/login` | Login local, botón GIS configurable y enlaces a registro, recuperación y reenvío |
| `/registro` | Registro sin inicio automático de sesión; resultado Revisa tu correo y reenvío |
| `/verificar-correo` | Lee el fragmento, limpia URL y verifica; éxito o error genérico con reenvío |
| `/recuperar-contrasena` | Solicitud por correo con resultado no enumerativo |
| `/restablecer-contrasena` | Token en memoria, contraseña nueva y confirmación; éxito ofrece login |
| `/verificar-correo.html` | Ruta explícita a la misma vista de verificación |
| `/restablecer-contrasena.html` | Ruta explícita a la misma vista de restablecimiento |
| `/app` | Shell protegida existente |

Login, registro y recuperación redirigen a `/app` si ya existe sesión autenticada. Verificación y restablecimiento permanecen públicos incluso con sesión: permiten completar enlaces recibidos. Un restablecimiento exitoso limpia la sesión local, ya que backend revoca sus refresh; no hace auto-login. El fallback 404 se conserva.

### Contratos backend inspeccionados

Todos los cuerpos son JSON y todos los endpoints usan POST bajo `/api/v1/usuarios`:

| Endpoint | Request real | Éxito |
| --- | --- | --- |
| `/registro` | `{ correo, contrasena }` | 201: `{ idUsuario, correo, estado, rol, correoVerificado }` |
| `/verificar-correo` | `{ token }` | 200: `{ mensaje }` |
| `/reenviar-verificacion` | `{ correo }` | 200: `{ mensaje }` genérico |
| `/contrasena/recuperacion/solicitar` | `{ correo }` | 200: `{ mensaje }` genérico |
| `/contrasena/recuperacion/restablecer` | `{ token, nuevaContrasena }` | 200: `{ mensaje }`, sin sesión |
| `/login/google` | `{ idToken, dispositivo }` | 200: mismo `LoginResponse` del login local |

Se inspeccionaron DTOs, controllers, servicios, `PasswordConfig`, `PasswordBlocklistService`, `SmtpCorreoService`, `verificar-correo.html/.js` y `RECUPERACION_CONTRASENA.md`. El frontend no muestra detalles internos de ProblemDetail. Entradas/token inválidos y política rechazada producen 400; registro duplicado puede devolver 409. Google puede rechazar la identidad o el acceso, y devolver 409 para conflicto/vinculación requerida. Errores de servicio/red no se presentan como correos enviados ni operaciones completadas.

Correo máximo 150 caracteres. Contraseñas nuevas: normalización NFC y 15–128 puntos de código, con al menos una mayúscula, una minúscula, un dígito decimal y un carácter especial. Confirmación solo en frontend, comparada tras NFC; nunca viaja al backend. La blocklist permanece bajo autoridad backend: ante rechazo se pide elegir otra contraseña sin copiar la lista al cliente. Ninguna contraseña ni token de enlace se persiste.

### Enlaces de email y configuración del backend

El formato real es `${FITTRACK_APP_BASE_URL}/verificar-correo.html#token=...` y `${FITTRACK_APP_BASE_URL}/restablecer-contrasena.html#token=...`. Se conserva el fragmento, con 43 caracteres Base64URL, y se ofrecen rutas explícitas `.html`; no se cambian contratos ni templates backend. La ruta Vue limpia el fragmento con `router.replace` antes de enviar el POST. El token permanece únicamente en memoria durante la operación/vista. La página establece `Referrer-Policy: no-referrer` mediante meta; no incorpora analytics.

**Configuración necesaria para probar los correos con Vue:** establecer externamente `FITTRACK_APP_BASE_URL=http://localhost:5173` en el entorno backend, con SMTP configurado, y reiniciar el backend. No se modificó su configuración en esta tarea. Si la base sigue apuntando a 8080, la verificación abrirá la página estática backend existente y el enlace de restablecimiento no alcanzará Vue. En producción configurar el servidor SPA para servir index.html también en las rutas `.html`.

Verificación expira por defecto en 24 h; recuperación en 30 min. Reenvío y recuperación tienen cooldown backend por defecto de 60 s, configurable. El reenvío muestra una espera visual local de 60 s tras un 200: refleja el valor por defecto, no sincroniza un cooldown personalizado ni reemplaza rate limiting. Los mensajes permanecen genéricos. HTTP 200 significa solicitud procesada; no garantiza entrega SMTP, ya que el backend puede omitir envío por cooldown, cuenta inexistente o estado de cuenta, y registrar fallos de correo sin cambiar el éxito de la operación.

### Google Identity Services

Variables públicas en `.env.example`:

```dotenv
VITE_API_BASE_URL=http://localhost:8080
VITE_GOOGLE_CLIENT_ID=
```

El Client ID no es secreto. Para habilitar Google, configurar un Client ID web en `.env` local (ignorado), reiniciar Vite y autorizar **`http://localhost:5173`** como origen JavaScript en Google Cloud. El backend debe aceptar el mismo Client ID/audience mediante su configuración existente. No se cambia Google Cloud ni se incluye Client Secret.

Sin Client ID, Google muestra configuración pendiente y no descarga GIS; el login local sigue operativo. Con Client ID, `api/google.ts` carga una sola librería oficial desde `https://accounts.google.com/gsi/client` (timeout 15 s), inicializa `google.accounts.id.initialize` una vez por API y `GoogleSignIn.vue` usa `renderButton` en modo popup. El idioma del botón se actualiza con ES/EN. La callback recibe `credential` y la envía como **`idToken`** al backend. No decodifica ni confía en claims del JWT, ni usa OAuth access token, gapi.auth2 o authorization code.

`loginGoogle` y login local comparten `startSession` en el store existente: access en memoria, refresh solo en sessionStorage, usuario, `/me` y navegación a `/app`. Si backend o `/me` fallan se limpian credenciales. No hay segundo store. Referencia oficial: [GIS JavaScript API](https://developers.google.com/identity/gsi/web/reference/js-reference).

Se manejan carga fallida, Client ID ausente, credential ausente, rechazo backend y errores de red. GIS popup no expone un `error_callback` genérico: después de pulsar el botón se informa cómo reintentar/usar correo; si no llega credential en 60 s, muestra acceso no completado. Es una ayuda visual, no prueba de cancelación. No se bloquea el login local mientras se espera el popup. Las callbacks tardías tras desmontar la vista se ignoran.

### Pruebas y validación F2

Vitest usa fetch y GIS simulados; no llama a Google, SMTP ni backend real. La suite cubre flujos existentes, reglas Unicode, registro y confirmación, éxito/error, reenvío y cooldown, verificación/token ausente, limpieza de URL, recuperación no enumerativa, restablecimiento, rutas/alias, Google sin configuración, credential exitosa, errores y credenciales eliminadas, preferencias y traducciones ES/EN.

Validación manual real comunicada por la responsable del proyecto el 9 de noviembre de 2026: registro con correo real, envío mediante Brevo SMTP configurado por entorno, recepción y verificación desde el enlace, login local verificado, recuperación y restablecimiento, rechazo de contraseña anterior y acceso con la nueva, Google Sign-In, restauración tras recarga, logout y redirección de `/app` sin sesión. Las rutas `.html` de ambos flujos y el checklist dinámico de contraseña fueron confirmados visualmente. No se incorporan correos personales, credenciales ni tokens a esta documentación.

No se atribuye a esa validación una auditoría exhaustiva de accesibilidad/responsive ni casos manuales adicionales de fallos de proveedor, expiración, conflictos de identidad o todos los idiomas/temas. La limitación XSS de sessionStorage sigue vigente.

Resultados automáticos iniciales F2, anteriores al ajuste de política y rutas: **37 pruebas aprobadas en 4 archivos**, lint sin errores ni advertencias, typecheck y build correctos. `git diff --check` correcto; backend, ML y migraciones V1–V9 intactos, sin V10 ni secretos añadidos. `node_modules`, `dist` y `.env` real permanecen ignorados. No se realizó commit ni push.


### Ajuste de política de contraseñas nuevas

Registro y restablecimiento comparten exactamente cinco requisitos: 15–128 caracteres tras NFC, una letra mayúscula (Lu), una minúscula (Ll), un dígito decimal (Nd) y puntuación o símbolo (P/S). Estos últimos incluyen emojis y puntuación internacional; espacios, marcas combinantes y controles no cuentan como especial. Se conservan espacios dentro de la contraseña, sin recortarlos.

Backend valida obligatoriamente en `PasswordBlocklistService` antes de guardar la contraseña, conservando además la blocklist. Frontend comparte `passwordRequirements` en ambos formularios: lista reactiva de requisitos y error específico del primer requisito pendiente, con textos ES/EN sin terminología técnica. La confirmación sigue siendo solo frontend. NFC mantiene equivalencia entre formas compuestas/descompuestas al validar y autenticar. Login y hashing no incorporan requisitos de composición: las credenciales existentes siguen siendo válidas según el flujo previo.

Verificación del ajuste: 87 pruebas backend pertinentes aprobadas y suite completa con 221 pruebas aprobadas (sin fallos, errores ni omisiones); frontend con 48 pruebas aprobadas, lint sin errores ni advertencias, typecheck y build correctos. `git diff --check` correcto. Sin commit ni push.


### Auditoría final F2 — 9 de noviembre de 2026

- `mvnw.cmd verify`: BUILD SUCCESS, 221 pruebas Java, 0 fallos, 0 errores y 0 omisiones; empaquetado y repackage del JAR correctos.
- `node --test src/test/js/verificar-correo.test.cjs`: 1 prueba Node con 4 casos aprobados.
- Frontend: 58 pruebas en 5 archivos; lint sin errores ni advertencias, typecheck y build de producción correctos.
- No existen perfiles Maven adicionales ni Failsafe configurado. Se ejecutó el contexto Spring con perfil test y pruebas MockMvc/transacciones simuladas; no constituyen integración automática con PostgreSQL, Google o SMTP reales. La evidencia externa de esos flujos procede de la validación manual reportada arriba.
- Configuración SMTP genérica por entorno: el cambio entre capturador local y proveedor real no requiere modificar lógica de negocio. Los fallos de transporte se manejan sin incluir contenido sensible en logs; no hay garantía durable de entrega ni reintentos automáticos.
- Revisión de secretos del árbol versionable: sin credenciales reales detectadas; `.env` local ignorado y no rastreado, `.env.example` sin secretos, datos sensibles de backend solo por entorno. El Client ID público de desarrollo continúa en configuración local, no en el código productivo.
- Recuperación y reenvío ofrecen mensajes genéricos. Limitación existente: registro devuelve 409 para un correo duplicado, por lo que no ofrece no enumeración completa a nivel API. Se mantiene el contrato validado.
- Revisión estática de labels, mensajes, teclado, foco, movimiento reducido y breakpoints sin cambios visuales adicionales. Una auditoría formal con tecnologías de asistencia y todos los tamaños queda fuera de esta revisión.
- `git diff --check` correcto. No se modificaron ML, Flutter, migraciones ni documentación académica. Sin commit ni push.

## Cierre postdefensa

Para aceptación Web y publicación, usa la [validación integral](../entregables/postdefensa/cierre-integral/05-VALIDACION-INTEGRAL.md) y el [plan de release](../entregables/postdefensa/cierre-integral/06-RELEASE-Y-DESPLIEGUE.md). Progreso incluye la comparación por ejercicio en Todo el tiempo. Admin incluye revisión de experiencias con consentimiento vigente.
