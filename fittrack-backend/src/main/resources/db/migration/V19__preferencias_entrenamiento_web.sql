CREATE TABLE preferencias_entrenamiento_web (
    id_usuario BIGINT PRIMARY KEY REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    inicio_gradual BOOLEAN NOT NULL,
    limitar_equipo BOOLEAN NOT NULL,
    equipos BIGINT[] NOT NULL,
    CHECK (cardinality(equipos) <= 40),
    CHECK (limitar_equipo OR cardinality(equipos) = 0)
);
