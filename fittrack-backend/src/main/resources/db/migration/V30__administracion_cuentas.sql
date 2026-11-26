ALTER TABLE usuarios ADD COLUMN version_acceso BIGINT NOT NULL DEFAULT 0;

CREATE TABLE auditoria_administrativa (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_administrador BIGINT NOT NULL REFERENCES usuarios(id_usuario),
    id_usuario BIGINT NOT NULL REFERENCES usuarios(id_usuario),
    estado_anterior VARCHAR(20) NOT NULL,
    estado_nuevo VARCHAR(20) NOT NULL,
    fecha TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE limites_acceso (
    clave VARCHAR(64) PRIMARY KEY,
    intentos INTEGER NOT NULL,
    vence TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_limites_acceso_vence ON limites_acceso(vence);

CREATE TABLE solicitudes_ayuda (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    correo VARCHAR(150) NOT NULL,
    descripcion VARCHAR(1000) NOT NULL,
    fecha TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
