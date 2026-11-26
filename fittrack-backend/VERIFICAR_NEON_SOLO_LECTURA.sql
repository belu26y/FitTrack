-- Ejecutar en la rama y base de producción confirmadas en Neon.
-- Si Render muestra otro usuario efectivo, sustituir las referencias al rol.
BEGIN READ ONLY;
SET LOCAL statement_timeout = '10s';

SELECT current_database() AS base, current_user AS rol_de_consulta,
       current_setting('server_encoding') AS codificacion,
       current_setting('server_version') AS version_postgresql;

SELECT n.nspname AS esquema_flyway
FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
WHERE c.relname = 'flyway_schema_history' AND c.relkind IN ('r', 'p');

SELECT installed_rank, version, script, checksum, success
FROM public.flyway_schema_history
ORDER BY installed_rank;

SELECT rolname, rolsuper, rolcreatedb, rolcreaterole, rolbypassrls
FROM pg_roles WHERE rolname = 'fittrack_app_render';

WITH rol AS (SELECT oid FROM pg_roles WHERE rolname = 'fittrack_app_render'),
operaciones(tabla, permiso) AS (
    SELECT tabla, unnest(permisos) FROM (VALUES
        ('ajustes_ergonomicos_equipo', ARRAY['SELECT']),
        ('usuarios', ARRAY['SELECT','INSERT','UPDATE']),
        ('roles', ARRAY['SELECT']),
        ('sesiones_usuario', ARRAY['SELECT','INSERT','UPDATE']),
        ('tokens_recuperacion_contrasena', ARRAY['SELECT','INSERT','UPDATE']),
        ('ejercicios', ARRAY['SELECT','INSERT','UPDATE']),
        ('ejercicios_musculos', ARRAY['SELECT','INSERT','DELETE']),
        ('ejercicios_equipamientos', ARRAY['SELECT','INSERT','UPDATE','DELETE']),
        ('ejercicios_multimedia', ARRAY['SELECT','INSERT','UPDATE']),
        ('grupos_musculares', ARRAY['SELECT']),
        ('equipamientos', ARRAY['SELECT']),
        ('sesiones_entrenamiento', ARRAY['SELECT']),
        ('solicitudes_rutina_ia', ARRAY['SELECT']),
        ('rutinas', ARRAY['SELECT']),
        ('auditoria_administrativa', ARRAY['INSERT']),
        ('auditoria_catalogo_general', ARRAY['INSERT']),
        ('limites_acceso', ARRAY['SELECT','INSERT','UPDATE','DELETE']),
        ('solicitudes_ayuda', ARRAY['SELECT','INSERT','UPDATE']),
        ('atencion_solicitudes_ayuda', ARRAY['SELECT','INSERT'])
    ) AS requisitos(tabla, permisos)
)
SELECT tabla, permiso, to_regclass('public.' || tabla) IS NOT NULL AS existe,
       has_table_privilege(rol.oid, to_regclass('public.' || tabla), permiso) AS permiso_tabla
FROM operaciones LEFT JOIN rol ON true
ORDER BY tabla, permiso;

WITH rol AS (SELECT oid FROM pg_roles WHERE rolname = 'fittrack_app_render')
SELECT has_database_privilege(oid, current_database(), 'CONNECT') AS conectar,
       has_schema_privilege(oid, 'public', 'USAGE') AS usar_esquema,
       has_any_column_privilege(oid, to_regclass('public.roles'), 'UPDATE') AS bloquear_roles,
       has_any_column_privilege(oid, to_regclass('public.ejercicios'), 'UPDATE') AS bloquear_ejercicios
FROM rol;

SELECT table_name, column_name, data_type, is_nullable, column_default
FROM information_schema.columns
WHERE table_schema = 'public' AND (
    (table_name = 'ejercicios_equipamientos' AND column_name = 'nombre_personalizado')
 OR (table_name = 'usuarios' AND column_name = 'version_acceso')
 OR (table_name = 'solicitudes_ayuda' AND column_name = 'estado')
)
ORDER BY table_name, column_name;

SELECT c.relname AS tabla, a.attname AS columna, s.relname AS secuencia,
       a.attidentity <> '' AS identidad,
       has_sequence_privilege(r.oid, s.oid, 'USAGE') AS permiso_usage
FROM pg_depend d
JOIN pg_class s ON s.oid = d.objid AND s.relkind = 'S'
JOIN pg_class c ON c.oid = d.refobjid
JOIN pg_namespace n ON n.oid = c.relnamespace AND n.nspname = 'public'
JOIN pg_attribute a ON a.attrelid = c.oid AND a.attnum = d.refobjsubid
LEFT JOIN pg_roles r ON r.rolname = 'fittrack_app_render'
WHERE d.classid = 'pg_class'::regclass AND d.refclassid = 'pg_class'::regclass
  AND d.deptype IN ('a', 'i')
  AND c.relname IN ('usuarios', 'sesiones_usuario', 'tokens_recuperacion_contrasena',
                    'ejercicios', 'solicitudes_ayuda', 'atencion_solicitudes_ayuda',
                    'auditoria_administrativa', 'auditoria_catalogo_general')
ORDER BY tabla, columna;

ROLLBACK;
