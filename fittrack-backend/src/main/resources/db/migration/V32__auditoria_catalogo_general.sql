CREATE TABLE auditoria_catalogo_general (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    id_administrador BIGINT NOT NULL REFERENCES usuarios(id_usuario),
    id_ejercicio BIGINT NOT NULL REFERENCES ejercicios(id_ejercicio),
    accion VARCHAR(12) NOT NULL CHECK (accion IN ('CREAR','EDITAR','ARCHIVAR','RESTAURAR')),
    fecha TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
