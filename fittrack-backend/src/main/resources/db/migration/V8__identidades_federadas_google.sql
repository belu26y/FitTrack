-- NULL representa ausencia de credencial local; nunca una contraseña vacía.
ALTER TABLE usuarios ALTER COLUMN contrasena_hash DROP NOT NULL;

CREATE TABLE identidades_federadas (
    id_identidad BIGSERIAL PRIMARY KEY,
    id_usuario BIGINT NOT NULL,
    proveedor VARCHAR(30) NOT NULL,
    subject_proveedor VARCHAR(255) NOT NULL,
    correo_proveedor VARCHAR(150),
    email_verificado_proveedor BOOLEAN NOT NULL DEFAULT FALSE,
    fecha_vinculacion TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ultimo_login TIMESTAMPTZ,
    CONSTRAINT fk_identidades_usuario FOREIGN KEY (id_usuario)
        REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    CONSTRAINT chk_identidades_proveedor CHECK (proveedor IN ('GOOGLE')),
    CONSTRAINT uq_identidades_subject UNIQUE (proveedor, subject_proveedor),
    CONSTRAINT uq_identidades_usuario_proveedor UNIQUE (id_usuario, proveedor)
);
