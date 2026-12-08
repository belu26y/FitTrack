CREATE TABLE registro_actividad (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    fecha TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    id_usuario BIGINT,
    categoria VARCHAR(20) NOT NULL,
    accion VARCHAR(40) NOT NULL,
    resultado VARCHAR(12) NOT NULL CHECK (resultado IN ('CORRECTO','FALLIDO','SOLICITADO'))
);
CREATE INDEX registro_actividad_fecha_idx ON registro_actividad (fecha DESC, id DESC);
CREATE INDEX registro_actividad_usuario_idx ON registro_actividad (id_usuario, fecha DESC);
CREATE INDEX registro_actividad_categoria_idx ON registro_actividad (categoria, fecha DESC);

DO $permisos$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'fittrack_app_render') THEN
        GRANT SELECT, INSERT ON registro_actividad TO fittrack_app_render;
        GRANT SELECT (id, fecha, id_administrador, accion)
            ON auditoria_catalogo_general TO fittrack_app_render;
        GRANT SELECT (id, fecha, id_administrador, estado_nuevo)
            ON auditoria_administrativa TO fittrack_app_render;
        GRANT SELECT (id, fecha, id_administrador)
            ON atencion_solicitudes_ayuda TO fittrack_app_render;
    END IF;
END;
$permisos$;
