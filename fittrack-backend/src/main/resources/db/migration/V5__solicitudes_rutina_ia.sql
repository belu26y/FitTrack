-- Historial de solicitudes al generador de rutinas basicas orientativas.
-- La propuesta se vincula con una rutina solo cuando el usuario la guarda.
CREATE TABLE solicitudes_rutina_ia (
    id_solicitud BIGSERIAL PRIMARY KEY,
    id_usuario BIGINT NOT NULL,
    id_grupo_muscular_solicitado BIGINT,
    tipo_solicitud VARCHAR(30) NOT NULL DEFAULT 'RUTINA_ORIENTATIVA',
    datos_entrada JSONB NOT NULL,
    resultado_generado JSONB,
    estado VARCHAR(30) NOT NULL DEFAULT 'PENDIENTE',
    decision_usuario VARCHAR(20),
    id_rutina_guardada BIGINT,
    modelo_ia VARCHAR(100),
    fecha_solicitud TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_finalizacion TIMESTAMPTZ,

    -- RESTRICT conserva la trazabilidad y evita invalidar una decision GUARDADA.
    CONSTRAINT fk_solicitudes_ia_usuario
        FOREIGN KEY (id_usuario)
        REFERENCES usuarios(id_usuario)
        ON DELETE RESTRICT,

    CONSTRAINT fk_solicitudes_ia_grupo
        FOREIGN KEY (id_grupo_muscular_solicitado)
        REFERENCES grupos_musculares(id_grupo_muscular)
        ON DELETE RESTRICT,

    CONSTRAINT fk_solicitudes_ia_rutina
        FOREIGN KEY (id_rutina_guardada)
        REFERENCES rutinas(id_rutina)
        ON DELETE RESTRICT,

    CONSTRAINT chk_solicitudes_ia_tipo
        CHECK (tipo_solicitud = 'RUTINA_ORIENTATIVA'),

    -- Estado tecnico; el estado del generador se conserva en resultado_generado.
    CONSTRAINT chk_solicitudes_ia_estado
        CHECK (estado IN ('PENDIENTE', 'PROCESANDO', 'GENERADA', 'ERROR')),

    CONSTRAINT chk_solicitudes_ia_decision
        CHECK (
            decision_usuario IS NULL
            OR decision_usuario IN ('GUARDADA', 'DESCARTADA')
        ),

    CONSTRAINT chk_solicitudes_ia_fechas
        CHECK (
            fecha_finalizacion IS NULL
            OR fecha_finalizacion >= fecha_solicitud
        ),

    CONSTRAINT chk_solicitudes_ia_destino_guardado
        CHECK (
            (decision_usuario IS NULL AND id_rutina_guardada IS NULL)
            OR (decision_usuario = 'DESCARTADA' AND id_rutina_guardada IS NULL)
            OR (decision_usuario IS NOT NULL
                AND decision_usuario = 'GUARDADA' AND id_rutina_guardada IS NOT NULL)
        )
);

CREATE INDEX idx_solicitudes_ia_usuario_fecha
    ON solicitudes_rutina_ia (id_usuario, fecha_solicitud DESC);
