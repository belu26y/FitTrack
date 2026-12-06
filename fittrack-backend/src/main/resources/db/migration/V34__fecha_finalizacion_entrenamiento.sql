ALTER TABLE sesiones_entrenamiento ADD COLUMN finalizado_en TIMESTAMPTZ;

DO $permisos$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname='fittrack_app_render') THEN
        GRANT SELECT (finalizado_en), UPDATE (finalizado_en) ON sesiones_entrenamiento TO fittrack_app_render;
    END IF;
END;
$permisos$;
