# Preparación del despliegue de FITTRACK Web y Admin

Revisión del 26 de noviembre de 2026, Bolivia.

## A. Repositorio e infraestructura

- Rama local `codex/fase-1-personalizacion`, sin rama de seguimiento. `origin/main` coincide con la referencia consultada en GitHub, `24faa93182c2f942cab68a02db24c0823b376b67`. La rama local está un commit por delante y cero por detrás. El commit `d86359b` no está en `main` y no se encontró una rama remota con el mismo nombre. Esto no determina si otra referencia contiene ese commit.
- Antes de este informe había 85 archivos modificados y 21 nuevos sin seguimiento, ninguno preparado en el índice. El inventario incluye 55 archivos de backend, 37 de Vue, 13 de Flutter y `AGENTS.md`. Para reproducirlo, ejecutar `git status --short --untracked-files=all`, `git diff --name-status origin/main` y `git ls-files --others --exclude-standard`.
- `git diff --check` no detectó errores de espacios. La búsqueda básica de patrones de credenciales en cambios y archivos nuevos no encontró coincidencias. El archivo `.env` local, el respaldo SQL local, los resultados de compilación y el entorno virtual están ignorados. Revisar de nuevo el contenido exacto que se preparará para publicar, incluidos archivos nuevos y secretos fuera de los patrones comprobados.
- Mantener GitHub `belu26y/FitTrack`, Render `fittrack-backend` y `fittrack-ml`, Vercel `fittrack-web` y Neon actual. Registrar desde sus paneles los commits efectivamente publicados, la rama, el directorio raíz y las reglas de despliegue automático antes de publicar. La referencia `main` por sí sola no identifica los artefactos en producción.
- El informe, el historial de Flyway y [el procedimiento del primer administrador](ADMIN_FASE_1.md) forman el punto de partida. Antes de autorizar, anexar resultados de permisos, recuperación, proveedores y versiones desplegadas. Mantener cambios locales de Flutter fuera de la publicación web salvo decisión expresa. Redactar futuros commits en español y conservar el historial.

## B. Pruebas actuales

| Prueba | Resultado |
| --- | --- |
| Vue | 319 aprobadas, 0 fallidas |
| Vue lint y compilación | Aprobados |
| Spring con PostgreSQL local | 449 aprobadas, 0 fallidas o con error, 17 omitidas de 466 |
| Python/FastAPI | Sin nueva ejecución del conjunto Python. No hay diferencias en `fittrack-ml` frente a `origin/main`. La suite de Spring cubre los contratos que usa el backend, incluida salud. |

Las 17 omisiones de Spring corresponden a pruebas optativas que requieren habilitación explícita. Dos requieren `FITTRACK_BROWSER_QA`, cinco `FITTRACK_PERSONALIZACION_BROWSER_QA`, cinco `FITTRACK_PERSONALIZACION_CONTROLADA`, cuatro `FITTRACK_JORNADA_QA` y una `FITTRACK_ROTAR_DEMOS`. La rotación de cuentas de demostración quedó deshabilitada. La ejecución de esta revisión fue automatizada y local. Conserva el resultado en `target/predeploy-audit.log`.

## C. Flyway y compatibilidad

PostgreSQL local 18.6, en `127.0.0.1:55438`, confirmó V28–V32 exitosas en el historial. No se identificó acceso de solo lectura autorizado a Neon. El estado de producción sigue pendiente.

| Versión | Efecto y dependencia |
| --- | --- |
| V29 | Añade el nombre personalizado nullable a `ejercicios_equipamientos` y su validación. Conserva asignaciones anteriores sin nombre. |
| V30 | Añade la versión de acceso de cuentas con valor inicial 0 y crea auditoría administrativa, límites de acceso y solicitudes de ayuda. |
| V31 | Depende de V30. Amplía la atención de solicitudes, mantiene las anteriores inicialmente pendientes y añade tablas, relaciones e índices para su historial. |
| V32 | Añade auditoría del catálogo global con relaciones al actor y al ejercicio. Requiere las tablas previas de cuentas y ejercicios. |

El tramo V29–V32 no agrega extensiones, funciones ni disparadores propios. Revisar identidades y secuencias del esquema, restricciones y propietarios junto con el rol ejecutor. La búsqueda de nombres usa funciones incorporadas y requiere verificar UTF-8. Spring inicia Flyway por defecto y valida el esquema con JPA. Definir quién ejecuta las migraciones y evitar que otro proceso las intente aplicar al arrancar.

Con una sesión de lectura autorizada en el proyecto, rama y base correctos, ejecutar las siguientes comprobaciones sin copiar el DSN ni usar credenciales en la línea de comandos. Confirmar el esquema usado por Flyway antes de consultar su tabla.

```sql
BEGIN READ ONLY;
SHOW server_encoding;
SHOW server_version;
SELECT to_regclass('public.flyway_schema_history') AS historial;
SELECT installed_rank, version, script, checksum, success
FROM public.flyway_schema_history
ORDER BY installed_rank;
SELECT rolname, rolsuper, rolcreatedb, rolcreaterole, rolbypassrls
FROM pg_roles WHERE rolname = 'fittrack_app_render';
ROLLBACK;
```

Si el historial está en otro esquema, consultar el indicado por la configuración. Comparar el historial completo y los checksums con Flyway `validate` del artefacto candidato, usando una conexión de lectura autorizada. Confirmar que las versiones aplicadas forman un tramo íntegro y que las pendientes son las esperadas. Revisar errores, versiones faltantes y discrepancias antes de avanzar. Comprobar columnas, restricciones, relaciones, secuencias y triggers ya existentes en los objetos afectados antes de autorizar la operación.

## D. Permisos de Render

El rol `fittrack_app_render` no existe en la copia local auditada. Las pruebas locales no acreditan sus permisos efectivos en Neon.

| Objeto u operación | Acceso que revisar |
| --- | --- |
| Base, esquema y Flyway | `CONNECT` y `USAGE` para el servicio. El ejecutor de migraciones necesita administrar el historial, crear objetos en el esquema, propiedad suficiente para alterar tablas y acceso a las referencias de claves foráneas. Mantener separados sus privilegios de los del servicio. |
| `ejercicios` y relaciones con músculos/equipamientos | Lectura y escritura de las rutas vigentes. Revisar `DELETE` donde se reemplazan relaciones, `UPDATE` para archivado/restauración y los bloqueos de filas usados por entrenamiento. |
| `usuarios`, `roles`, sesiones y tokens | Lectura y las escrituras ya usadas por registro, cambios de estado y revocación. El bloqueo `SELECT ... FOR UPDATE` sobre `roles` necesita `SELECT` sobre las columnas consultadas y `UPDATE` sobre al menos una columna, aun cuando la consulta no modifique la fila. Verificar y ensayar el permiso compatible más estrecho. |
| `auditoria_administrativa`, `auditoria_catalogo_general` | Inserción de eventos y lectura solo donde exista una consulta que la requiera. |
| `limites_acceso` | Lectura, inserción, actualización y borrado por limpieza. |
| `solicitudes_ayuda`, `atencion_solicitudes_ayuda` | Lectura, inserción y actualización en solicitudes. Lectura e inserción en su historial. |
| Dashboard y ergonomía | `SELECT` efectivo en las tablas de agregados y en `ajustes_ergonomicos_equipo`, que ya causó un fallo de permisos. |
| Secuencias | Revisar las usadas explícitamente con `nextval()` o por defaults de tipo serial. Comprobar el permiso efectivo necesario para cada operación y ensayar las inserciones reales con el rol del servicio. |

Después de comprobar que existen el rol y los objetos, verificar cada operación por separado con `has_table_privilege`, `has_column_privilege` (incluido `roles`), `has_schema_privilege` y `has_sequence_privilege`. Identificar secuencias asociadas con `pg_get_serial_sequence`. Ejemplos de comprobación sin escrituras:

```sql
BEGIN READ ONLY;
SELECT has_schema_privilege('fittrack_app_render', 'public', 'USAGE');
SELECT has_table_privilege(
    'fittrack_app_render', 'public.ajustes_ergonomicos_equipo', 'SELECT');
SELECT has_any_column_privilege('fittrack_app_render', 'public.roles', 'UPDATE');
ROLLBACK;
```

Revisar también membresías heredadas, políticas de acceso por fila, propietarios y permisos por defecto. Evitar superusuario, propiedad general, permisos globales sobre todas las tablas y privilegios de modificación sobre auditorías. Ensayar las operaciones de escritura con privilegios equivalentes en PostgreSQL local aislado. [Privilegios de bloqueo en PostgreSQL](https://www.postgresql.org/docs/18/sql-select.html)

## E. Riesgos de seguridad y primer administrador

- Los controladores de acceso y ayuda usan `getRemoteAddr()`. La revisión del código no acredita que Render entregue la dirección real al proceso. Una dirección compartida de proxy puede agrupar límites de distintos usuarios. Antes de publicar, identificar la cadena efectiva, el ingreso directo permitido, la cabecera que controla el borde y los saltos confiables. Verificar que dos redes distintas se distingan y que valores de cliente ajenos a esa cadena no influyan en la identidad usada por los límites. [Tratamiento de direcciones detrás del proxy de Render](https://render.com/articles/host-pocketbase-on-render)
- En Spring se verificaron localmente login, verificación, recuperación y reenvío, revocación de acceso y refresco tras logout, límites de intentos, reglas de roles, suspensión, reactivación y protección del último administrador. La dirección real detrás de Render y la entrega de correo quedan fuera de esa evidencia.
- Tras autorización expresa, seguir el [procedimiento de ADMIN_FASE_1.md](ADMIN_FASE_1.md). Confirmar con su titular una cuenta real habilitada y con correo verificado. Usar una conexión administrativa protegida, bloquear el rol en la transacción, exigir que se actualice exactamente la cuenta revisada, invalidar sus sesiones y confirmar el cambio. Solicitar un nuevo inicio y comprobar acceso administrativo y denegación para un usuario normal. Registrar solo metadatos operativos, manteniendo credenciales y tokens fuera de Git y registros.

## F. Integraciones reales pendientes

- Google Sign-In real con los orígenes y el cliente configurados para la Web publicada. Ensayar inicio con cuenta autorizada y los flujos de errores. En esta revisión se comprobó el contrato local.
- Correo real de verificación y de recuperación, incluido reenvío. Confirmar recepción, origen/dominio de los enlaces, vencimiento y uso seguro mediante buzones autorizados. Las pruebas locales no acreditan entrega externa.
- Comprobar conectividad Render → Neon y Render → FastAPI con configuración real. Para FastAPI basta la señal de salud existente. Mantener versión y modelo actuales.

## G. Orden exacto propuesto

1. Cerrar las condiciones de la sección I y obtener autorización de publicación. Registrar artefactos activos y reversibles, revisar ramas y autodespliegues de los tres servicios y definir cómo conservar el orden sin publicar accidentalmente `fittrack-ml`. Revisar el conjunto exacto de cambios antes de preparar commits.
2. Confirmar el punto de recuperación y comprobar un respaldo restaurable según H. Validar en local PostgreSQL las migraciones con datos representativos y permisos equivalentes, así como Web anterior con Spring nuevo.
3. Ejecutar Flyway con el propietario autorizado y aplicar únicamente las versiones pendientes en orden. Verificar historial, checksums, estado de los objetos y permisos antes de avanzar. Si falla, detener la publicación y conservar evidencia.
4. Publicar primero Spring Boot en Render. Verificar arranque, versión, conexión a PostgreSQL e IA, login, renovación y cierre de sesión, denegación de Admin a cuentas normales y operaciones administrativas autorizadas. Comprobar Web anterior contra Spring nuevo.
5. Publicar Vue en Vercel solo con el backend estable. Verificar registro e inicio, perfil y preferencias, ejercicios, rutinas manuales e IA, plan semanal, entrenamientos, progreso, recuperación y las secciones de Admin con una cuenta autorizada. Verificar plazos de correo y sesión con proveedores reales en el momento del plan que corresponda. [Despliegues de Render](https://render.com/docs/deploys)

Publicar Vue primero puede dejar funciones de equipamiento y Admin apuntando a un contrato anterior. Con Spring nuevo, los tokens de acceso antiguos sin vínculo de sesión pueden rechazarse. Verificar renovación y ofrecer nuevo inicio de sesión cuando corresponda. El retorno a un backend anterior puede reabrir el problema de revocación de sesiones y alterar el arranque de rutinas que ya referencian ejercicios globales archivados. Mantener pausado ese archivado durante la comprobación de compatibilidad.

## H. Respaldo y reversión

1. En Neon, confirmar cobertura y ventana efectiva de recuperación para la rama actual. Registrar punto y hora previos a migrar y acordar pérdida de datos y tiempo máximos admisibles. Cuando corresponda y se autorice, producir un respaldo lógico adicional cifrado, con acceso restringido y fuera del repositorio.
2. Ensayar restauración en PostgreSQL local aislado ya disponible, con datos autorizados y protegidos. Comprobar integridad, historial Flyway, propietarios, permisos efectivos, recuentos de referencia y operaciones principales. Registrar duración y resultado. [Estrategias de recuperación de Neon](https://neon.com/blog/database-recovery-strategies-to-help-you-sleep-at-night)
3. Ante un fallo de Vue, revertir a su artefacto anterior compatible. Ante un fallo de Spring, preferir una corrección hacia adelante cuando la revisión anterior debilite controles. Si se revierte, usar una revisión conocida y compatible, verificar sesiones y restricciones y mantener las migraciones aditivas. Verificar si el siguiente autodespliegue sobrescribiría la reversión. [Reversión de Vercel](https://vercel.com/docs/instant-rollback) · [Reversión de Render](https://render.com/docs/rollbacks)
4. Reservar la restauración de base para un incidente de datos. Requiere autorización, coordinación para detener escrituras, plan de conciliación de cambios posteriores al punto restaurado y pruebas antes de reanudar. Una reversión de aplicaciones no deshace Flyway.

## I. Condiciones para autorizar

- Historial y checksums de Neon, propietarios y privilegios efectivos comprobados. Gestión de cuentas, catálogo y ayuda ensayados con privilegios equivalentes a Render.
- Origen real detrás del proxy validado y comportamiento de los límites verificado.
- Versiones activas, autodespliegues, orden y compatibilidad cruzada comprobados. Revisión de secretos del conjunto final completada.
- Ventana efectiva de recuperación y restauración ensayada. Responsables y condiciones de parada acordados.
- Google y correo reales comprobados en las configuraciones autorizadas, o como control de la publicación antes de darla por aceptada, con criterio explícito de reversión. Cuenta definitiva y procedimiento de promoción revisados.

## J. Veredicto

**NO LISTO.** El resultado local permite preparar la publicación. Aún faltan verificaciones críticas en Neon y Render, evidencia de recuperación, versiones efectivamente desplegadas y comprobaciones con proveedores reales. Esta preparación conserva los cambios locales y solo añade el informe.
