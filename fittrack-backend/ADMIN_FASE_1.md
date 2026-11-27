# FITTRACK Admin · Fase 1

El panel web vive en `/admin`. La API administrativa exige el rol existente `ADMINISTRADOR`. Spring comprueba el rol vigente, la verificación y el estado con cada token de acceso. La suspensión revoca las sesiones y los enlaces de recuperación vigentes e invalida los tokens de acceso anteriores, incluso tras reactivar la cuenta. La auditoría registra el responsable, la cuenta, el cambio y la fecha.

## Primer administrador

1. Registra una cuenta individual mediante FITTRACK y verifica su correo. Confirma la identidad de su titular fuera de banda antes de elevar el rol.
2. Un operador autorizado ejecuta la siguiente transacción en la base objetivo con un rol de mantenimiento. Para esta fase, usar exclusivamente PostgreSQL local de pruebas. Introducir el correo verificado como variable de `psql`. No introducir contraseñas ni tokens.

```sql
\prompt 'Correo verificado para el primer administrador: ' admin_email
BEGIN;
SELECT id_rol FROM roles WHERE nombre = 'ADMINISTRADOR' AND activo FOR UPDATE;
UPDATE usuarios u
SET id_rol = r.id_rol, version_acceso = u.version_acceso + 1
FROM roles r
WHERE r.nombre = 'ADMINISTRADOR' AND r.activo
  AND u.correo = lower(trim(:'admin_email'))
  AND u.estado = 'ACTIVO' AND u.correo_verificado
  AND NOT EXISTS (SELECT 1 FROM usuarios a WHERE a.id_rol = r.id_rol)
RETURNING u.id_usuario AS administrador_id \gset
UPDATE sesiones_usuario SET fecha_revocacion = now()
WHERE id_usuario = :administrador_id AND fecha_revocacion IS NULL;
COMMIT;
```

Ejecutar con `psql -v ON_ERROR_STOP=1` para abortar si el cambio no devuelve una cuenta. Antes de cerrar psql, obtener el ID mediante `\echo :administrador_id`. Registrar en la bitácora de operación el operador, el ID, la fecha y el resultado del cambio inicial. El titular debe iniciar sesión de nuevo.

Para producción, confirmar previamente el correo activado y verificado, el entorno y la autorización expresa. Si ya existe algún administrador, la transacción inicial se detiene. Revisar esas asignaciones con el titular antes de acordar otro cambio. El rol se conserva en PostgreSQL después de los despliegues.

## Gestión de administradores

Configurar `FITTRACK_ADMIN_PRINCIPAL_ID` en Spring con el ID numérico de la cuenta permanente. Sin ese valor, la gestión de roles queda deshabilitada. El ID distingue una sola cuenta principal y PostgreSQL sigue siendo la fuente del rol. La cuenta principal debe tener una contraseña local vigente para confirmar cambios. Una cuenta creada con Google puede establecerla mediante la recuperación existente cuando tiene acceso a su correo verificado.

En **Gestionar administradores**, buscar una segunda cuenta activa y verificada, autorizarla y confirmar con la contraseña de la cuenta principal. El cambio y la revocación de las sesiones se guardan en la misma transacción que el historial. El titular de la segunda cuenta debe volver a iniciar sesión. Los administradores delegados pueden operar el panel. La cuenta principal es la única autorizada a cambiar roles y queda protegida contra suspensión y retirada desde la aplicación.

Para la defensa, utilizar dos cuentas sintéticas locales. Ejecutar el procedimiento inicial con la primera y configurar su ID. Entrar al panel, dar acceso a la segunda y mostrar el registro. Desde la segunda, comprobar que el listado administrativo funciona y la gestión de roles devuelve HTTP 403. Retirar su rol desde la primera, comprobar que su sesión anterior queda invalidada y que puede volver a entrar como usuaria. Mostrar el historial de los dos cambios. Usar exclusivamente la base local preparada para la demostración.

Publicar el cambio de Spring y Vue juntos después de autorizarlo. No requiere una migración. Para deshabilitar la gestión, retirar la variable de Spring y reiniciar. Los roles ya concedidos permanecen guardados. Revisarlos antes de desactivar la gestión o transferir la identidad principal.

## Operación y despliegue pendiente

- Los JWT nuevos incluyen la sesión asociada. Los JWT anteriores sin sesión requieren renovar el acceso o volver a iniciar sesión. La comprobación usa las sesiones existentes y no requiere una migración adicional.

- Aplicar Flyway V30 junto con cualquier migración previa aún pendiente, incluida V29. V30 añade la versión de acceso, la auditoría, los límites temporales y las solicitudes de ayuda.
- El inicio por contraseña limita cinco fallos por combinación de cuenta y origen, con un límite adicional por origen. La pausa predeterminada es de 15 minutos. El límite usa el origen que entrega el contenedor, sin leer cabeceras de origen directamente. Antes de desplegar detrás de un proxy, verificar que el contenedor recibe la IP real solo desde proxies de confianza. Una IP de proxy compartida agruparía usuarios.
- Soporte registra la dirección y descripción. Se aplican límites por origen y correo y se evita duplicar el mismo texto durante la ventana. Las solicitudes quedan en `solicitudes_ayuda` para el módulo de la fase siguiente. Restringir el acceso a esa tabla al personal autorizado.
- El catálogo administrativo permite crear, editar, archivar y restaurar ejercicios globales con rol `ADMINISTRADOR`. Flyway V32 añade el historial de estas operaciones.
- Archivar mantiene el ejercicio y sus referencias. Las rutinas existentes pueden seguir iniciándose con él y conservarlo al editarlas. Las selecciones nuevas y las sustituciones requieren que el ejercicio esté activo.
- La bandeja en `/admin?seccion=ayuda` usa las solicitudes existentes. Flyway V31 añade estado e historial de atención. Las solicitudes previas quedan pendientes y sus mensajes se conservan.
- La atención y las notas permanecen dentro de Admin. El servicio de correo existente está dedicado a verificación, recuperación y aviso de cambio de contraseña. Una respuesta de soporte requeriría un flujo de envío autorizado y una política de destinatarios.

## Preparación de publicación

1. Revisar el estado local de Git y validar el conjunto de cambios antes de autorizar un commit en español. Conservar el historial anterior.
2. Comparar las versiones y checksums Flyway de Neon con el repositorio usando un acceso autorizado de solo lectura. V29 a V32 se validan en PostgreSQL local. Neon no se consultó durante esta fase. Las migraciones usan SQL estándar de PostgreSQL y no requieren extensiones. Confirmar la versión y permisos en el entorno objetivo.
3. Antes de aplicar migraciones, preparar y verificar una copia recuperable de la base. Usar un rol de migración con permisos sobre el esquema, las tablas, los índices y las secuencias. El rol de ejecución de Render necesita acceso al esquema y las operaciones DML de la aplicación. Si Render ejecuta Flyway durante el arranque, su rol debe tener también los permisos de migración.
4. Comprobar que el backend existente y Vercel usan sus configuraciones compatibles de API, CORS y URL pública. Validar el origen real del cliente tras el proxy antes de confiar en los límites de acceso. Hacer un inicio y cierre de sesión de prueba. Los JWT sin sesión asociada requieren renovación o nuevo inicio.
5. Probar Google Sign-In con el cliente real y la entrega de recuperación con una cuenta autorizada. Promover al administrador definitivo con el procedimiento anterior y verificar los permisos desde las dos clases de cuenta.
6. Para revertir aplicación, conservar los artefactos anteriores compatibles. Dejar las migraciones aditivas aplicadas salvo indicación operativa distinta. Revertir a un backend anterior a la corrección de cierre de sesión reintroduciría el acceso tras el cierre. Recuperar la base desde una copia es el último recurso porque puede perder escrituras posteriores.

La carga actual de archivos usa `FITTRACK_UPLOAD_DIR` y una ruta local por defecto. No hay un volumen persistente confirmado para Render. El catálogo permite referencias HTTPS existentes. Autorizar y confirmar almacenamiento persistente antes de habilitar subida de archivos globales.
