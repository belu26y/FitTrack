CREATE TABLE perfil_entrenamiento (
    id_usuario bigint PRIMARY KEY REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    configuracion jsonb NOT NULL CHECK (jsonb_typeof(configuracion) = 'object')
);

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'fittrack_app_render') THEN
        GRANT SELECT, INSERT, UPDATE ON perfil_entrenamiento TO fittrack_app_render;
    END IF;
END $$;
