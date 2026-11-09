ALTER TABLE usuarios
    ADD COLUMN intentos_login_fallidos INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN ultimo_intento_login_fallido TIMESTAMPTZ,
    ADD COLUMN bloqueado_hasta TIMESTAMPTZ,
    ADD CONSTRAINT chk_usuarios_intentos_login CHECK (intentos_login_fallidos >= 0);

-- Fallará de forma explícita si existen duplicados históricos; revisar antes de aplicar.
CREATE UNIQUE INDEX uq_usuarios_correo_ci ON usuarios (LOWER(correo));

CREATE TABLE tokens_verificacion_correo (
    id_token BIGSERIAL PRIMARY KEY,
    id_usuario BIGINT NOT NULL REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    fecha_creacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    fecha_expiracion TIMESTAMPTZ NOT NULL,
    fecha_utilizacion TIMESTAMPTZ,
    fecha_invalidacion TIMESTAMPTZ,
    CONSTRAINT chk_token_correo_fechas CHECK (fecha_expiracion > fecha_creacion)
);
CREATE INDEX idx_tokens_correo_usuario ON tokens_verificacion_correo (id_usuario);
