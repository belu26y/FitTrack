CREATE TABLE evaluacion_entrenamiento_web (
    id_usuario BIGINT NOT NULL REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    id_ejercicio BIGINT NOT NULL REFERENCES ejercicios(id_ejercicio),
    experiencia VARCHAR(20) CHECK (experiencia IN ('NO_PROBADO','PUEDO','VARIANTE')),
    evitar BOOLEAN NOT NULL DEFAULT false,
    id_equipamiento BIGINT REFERENCES equipamientos(id_equipamiento),
    identificacion VARCHAR(100),
    ajuste VARCHAR(20) CHECK (ajuste IN ('COMPATIBLE','INCOMPATIBLE','DESCONOCIDO')),
    declarado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    procedencia VARCHAR(30) NOT NULL DEFAULT 'AUTODECLARADO_WEB' CHECK (procedencia='AUTODECLARADO_WEB'),
    PRIMARY KEY(id_usuario,id_ejercicio),
    CHECK ((id_equipamiento IS NULL AND identificacion IS NULL AND ajuste IS NULL)
        OR (id_equipamiento IS NOT NULL AND identificacion IS NOT NULL AND length(trim(identificacion)) BETWEEN 1 AND 100 AND ajuste IS NOT NULL))
);
-- No inferred variants: only curated, directional relationships with recorded evidence.
-- Empty until catalog review; users cannot write to this table.
CREATE TABLE ejercicios_variantes (
    id_origen BIGINT NOT NULL REFERENCES ejercicios(id_ejercicio),
    id_variante BIGINT NOT NULL REFERENCES ejercicios(id_ejercicio),
    fuente TEXT NOT NULL CHECK (length(trim(fuente))>0),
    verificado_en TIMESTAMPTZ NOT NULL,
    PRIMARY KEY(id_origen,id_variante),
    CHECK (id_origen<>id_variante)
);
