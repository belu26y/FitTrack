ALTER TABLE solicitudes_ayuda
    ADD COLUMN estado VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE',
    ADD CONSTRAINT chk_ayuda_estado CHECK (estado IN ('PENDIENTE','EN_REVISION','RESUELTA'));

CREATE INDEX idx_ayuda_recientes ON solicitudes_ayuda(fecha DESC,id DESC);
CREATE INDEX idx_ayuda_estado_recientes ON solicitudes_ayuda(estado,fecha DESC,id DESC);

CREATE TABLE atencion_solicitudes_ayuda (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_solicitud BIGINT NOT NULL REFERENCES solicitudes_ayuda(id),
    id_administrador BIGINT NOT NULL REFERENCES usuarios(id_usuario),
    fecha TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    estado_anterior VARCHAR(20),
    estado_nuevo VARCHAR(20),
    nota VARCHAR(2000),
    CHECK (
        (nota IS NOT NULL AND btrim(nota) <> '' AND estado_anterior IS NULL AND estado_nuevo IS NULL)
        OR (nota IS NULL AND estado_anterior IS NOT NULL AND estado_nuevo IS NOT NULL
            AND estado_anterior IN ('PENDIENTE','EN_REVISION','RESUELTA')
            AND estado_nuevo IN ('PENDIENTE','EN_REVISION','RESUELTA')
            AND estado_anterior <> estado_nuevo)
    )
);
CREATE INDEX idx_atencion_ayuda ON atencion_solicitudes_ayuda(id_solicitud,fecha DESC,id DESC);
