# FitTrack · Frontend F1 + F1.1

Base Vue 3 + TypeScript con Vite, Vue Router, Pinia y Vue I18n. No implementa módulos deportivos ni Google Sign-In.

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
- Google Sign-In no está integrado en el frontend; su botón permanece deshabilitado y marcado como próximo.
- Registro, verificación de correo y recuperación/restablecimiento de contraseña todavía no tienen interfaz web.
- Dashboard funcional, rutinas, entrenamientos, progreso, objetivos e IA no están implementados en frontend. La shell no presenta métricas inventadas.
- La validación responsive exhaustiva y la accesibilidad manual detallada siguen pendientes. La implementación incluye responsive, labels, foco visible y movimiento reducido; esto no equivale a una auditoría manual completa.
