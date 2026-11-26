-- Ejecutar solo tras V32, con autorización y un rol con opción de otorgar permisos.
-- ON_ERROR_STOP debe estar activo en psql. No concede acceso al esquema ni a todas sus tablas.
BEGIN;
SET LOCAL lock_timeout = '5s';

DO $permisos$
DECLARE
    requisito record;
    rol name := 'fittrack_app_render';
    objeto regclass;
    concedido boolean;
BEGIN
    FOR requisito IN
        SELECT * FROM (VALUES
            -- El bloqueo requiere UPDATE en alguna columna. Evitar el identificador y el estado.
            ('roles', 'UPDATE', 'descripcion'),
            ('ejercicios_equipamientos', 'SELECT', 'nombre_personalizado'),
            ('ejercicios_equipamientos', 'INSERT', 'nombre_personalizado'),
            ('ejercicios_equipamientos', 'UPDATE', 'nombre_personalizado'),
            ('usuarios', 'SELECT', 'version_acceso'),
            ('usuarios', 'INSERT', 'version_acceso'),
            ('usuarios', 'UPDATE', 'version_acceso'),
            ('limites_acceso', 'SELECT', NULL),
            ('limites_acceso', 'INSERT', NULL),
            ('limites_acceso', 'UPDATE', NULL),
            ('limites_acceso', 'DELETE', NULL),
            ('solicitudes_ayuda', 'SELECT', NULL),
            ('solicitudes_ayuda', 'INSERT', 'correo'),
            ('solicitudes_ayuda', 'INSERT', 'descripcion'),
            ('solicitudes_ayuda', 'UPDATE', 'estado'),
            ('atencion_solicitudes_ayuda', 'SELECT', NULL),
            ('atencion_solicitudes_ayuda', 'INSERT', 'id_solicitud'),
            ('atencion_solicitudes_ayuda', 'INSERT', 'id_administrador'),
            ('atencion_solicitudes_ayuda', 'INSERT', 'estado_anterior'),
            ('atencion_solicitudes_ayuda', 'INSERT', 'estado_nuevo'),
            ('atencion_solicitudes_ayuda', 'INSERT', 'nota'),
            ('auditoria_administrativa', 'INSERT', 'id_administrador'),
            ('auditoria_administrativa', 'INSERT', 'id_usuario'),
            ('auditoria_administrativa', 'INSERT', 'estado_anterior'),
            ('auditoria_administrativa', 'INSERT', 'estado_nuevo'),
            ('auditoria_catalogo_general', 'INSERT', 'id_administrador'),
            ('auditoria_catalogo_general', 'INSERT', 'id_ejercicio'),
            ('auditoria_catalogo_general', 'INSERT', 'accion')
        ) AS r(tabla, operacion, columna)
    LOOP
        objeto := format('public.%I', requisito.tabla)::regclass;
        concedido := CASE
            WHEN requisito.tabla = 'roles'
                THEN has_any_column_privilege(rol, objeto, 'UPDATE')
            WHEN requisito.columna IS NULL
                THEN has_table_privilege(rol, objeto, requisito.operacion)
            ELSE has_column_privilege(rol, objeto, requisito.columna, requisito.operacion)
        END;
        IF NOT concedido THEN
            EXECUTE format('GRANT %s%s ON TABLE %s TO %I',
                requisito.operacion,
                CASE WHEN requisito.columna IS NULL THEN ''
                    ELSE format(' (%I)', requisito.columna) END,
                objeto, rol);
            IF NOT (CASE
                WHEN requisito.columna IS NULL THEN has_table_privilege(rol, objeto, requisito.operacion)
                ELSE has_column_privilege(rol, objeto, requisito.columna, requisito.operacion)
            END) THEN
                RAISE EXCEPTION 'No se pudo otorgar % sobre % (%)', requisito.operacion, objeto, requisito.columna;
            END IF;
        END IF;
    END LOOP;
END;
$permisos$;

COMMIT;
