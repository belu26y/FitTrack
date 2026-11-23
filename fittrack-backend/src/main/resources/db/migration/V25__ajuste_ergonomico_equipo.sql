-- Documented user-height ranges for an identifiable device, never for an equipment category.
CREATE TABLE ajustes_ergonomicos_equipo (
    id_equipamiento BIGINT NOT NULL REFERENCES equipamientos(id_equipamiento),
    identificacion VARCHAR(100) NOT NULL CHECK (identificacion <> '' AND identificacion = lower(btrim(identificacion))),
    estatura_min_cm NUMERIC(5,2) NOT NULL CHECK (estatura_min_cm >= 50),
    estatura_max_cm NUMERIC(5,2) NOT NULL CHECK (estatura_max_cm <= 300 AND estatura_max_cm >= estatura_min_cm),
    fuente TEXT NOT NULL CHECK (length(btrim(fuente)) > 0),
    PRIMARY KEY (id_equipamiento, identificacion)
);
