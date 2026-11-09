CREATE TABLE tokens_recuperacion_contrasena (
    id_token BIGSERIAL PRIMARY KEY,
    id_usuario BIGINT NOT NULL REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    fecha_creacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_expiracion TIMESTAMPTZ NOT NULL,
    fecha_utilizacion TIMESTAMPTZ,
    fecha_invalidacion TIMESTAMPTZ,
    CONSTRAINT chk_token_recuperacion_fechas CHECK (fecha_expiracion > fecha_creacion)
);
CREATE INDEX idx_tokens_recuperacion_usuario ON tokens_recuperacion_contrasena (id_usuario);
