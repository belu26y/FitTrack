# Cierre por inactividad

El timeout se ejecuta únicamente con una cuenta autenticada en rutas protegidas. `SessionIdle`
se monta una sola vez en `App`; cambiar entre dashboard y perfil no reinicia el reloj.

## Configuración pública

- `VITE_SESSION_IDLE_TIMEOUT_MINUTES`: 30 por defecto.
- `VITE_SESSION_IDLE_WARNING_MINUTES`: 2 por defecto; la advertencia aparece a los 28 minutos.
- Se aceptan minutos positivos, incluidos decimales. Valores inválidos del timeout usan 30.
  Una advertencia inválida o mayor/igual al timeout usa el menor entre 2 minutos y medio timeout.
- Son variables de build de Vite. Después de cambiarlas hay que reiniciar desarrollo o reconstruir
  producción. `.env.example` contiene exclusivamente configuración pública.

## Actividad y reloj

Solo eventos nativos de usuario (`isTrusted`) de teclado, pointerdown, touchstart y scroll cuentan
como actividad. Los listeners son pasivos y capturan también scroll dentro de elementos.
Las escrituras en storage y la reprogramación se limitan a una por segundo de actividad.
El momento real de cada interacción permanece en memoria; sincronizar otra pestaña puede tener
una precisión de aproximadamente un segundo.

Refresh de tokens, peticiones HTTP, renders, navegación automática y timers no cuentan como
actividad. El botón «Continuar sesión» registra actividad explícita y oculta la advertencia.
El banner usa `role=alert`, un botón nativo y no roba ni atrapa el foco.

`Date.now()` es la fuente de verdad. Los eventos focus, visibilitychange al volver visible y
pageshow comprueban el tiempo transcurrido. Si el equipo estuvo suspendido más allá del límite,
la primera interacción no revive la sesión. Recargar conserva el timestamp de esa pestaña.
Desmontar elimina todos los listeners y timers; un login nuevo inicia otro ciclo.

## Pestañas y datos guardados

Las claves `fittrack.idle.activity.<idUsuario>` y `fittrack.idle.logout.<idUsuario>` aíslan cuentas
por identificador interno. Sus valores son únicamente timestamps numéricos, nunca correo,
credenciales, perfiles ni tokens. `localStorage` y su evento storage sincronizan actividad y cierre
por inactividad entre pestañas del mismo origen y cuenta. `sessionStorage` conserva el último
timestamp y la señal de cierre ya conocida en cada pestaña para distinguir una recarga de un login.

Cada pestaña utiliza su propio flujo de logout y su refresh token existente. El logout manual
afecta a esa pestaña; el cierre por inactividad se comunica a las demás. Si storage no está
disponible, el reloj local sigue funcionando, pero no se garantiza sincronización entre pestañas.
No existe sincronización entre navegadores, dispositivos u orígenes distintos.

## Logout y límites

Se reutiliza `auth.logout()`. Primero limpia credenciales locales, perfil y avisos dependientes de
la cuenta; luego revoca remotamente el refresh. Si había una rotación en curso, espera su resultado
para revocar el token rotado, sin restaurar la sesión local. Mientras termina la petición de logout,
el formulario de login puede permanecer en estado de carga hasta el timeout HTTP existente.

El cliente reemplaza la ruta por `/login` y muestra el motivo traducido. Los guards siguen
impidiendo recuperar una vista protegida mediante Back. Un fallo remoto no impide cerrar localmente;
sin conexión no puede garantizarse la revocación del refresh en el servidor. El servidor conserva
sus políticas existentes de expiración y autorización: este control de navegador no las sustituye.

## Pruebas

`pnpm test`, `pnpm lint`, `pnpm typecheck`, `pnpm build`. La suite de inactividad usa reloj simulado
para cubrir umbrales, suspensión, sincronización, rutas públicas, limpieza, ES/EN y ausencia de
listeners/timers duplicados. Las pruebas de auth cubren logout inmediato durante una rotación.
El backend no requiere cambios ni migraciones para esta funcionalidad.
