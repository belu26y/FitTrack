CREATE TABLE fotografias_perfil (
    id_usuario BIGINT PRIMARY KEY REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    foto BYTEA NOT NULL CHECK (octet_length(foto) BETWEEN 1 AND 262144)
);

DO $permisos$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname='fittrack_app_render') THEN
        GRANT SELECT, INSERT, UPDATE, DELETE ON fotografias_perfil TO fittrack_app_render;
    END IF;
END;
$permisos$;
