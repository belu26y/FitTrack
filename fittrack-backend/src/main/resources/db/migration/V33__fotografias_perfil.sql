CREATE TABLE fotografias_perfil (
    id_usuario BIGINT PRIMARY KEY REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    foto BYTEA NOT NULL CHECK (octet_length(foto) BETWEEN 1 AND 262144)
);
