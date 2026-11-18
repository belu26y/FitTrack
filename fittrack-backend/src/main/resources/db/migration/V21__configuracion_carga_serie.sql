CREATE TABLE configuraciones_carga_serie (
    id_serie BIGINT PRIMARY KEY REFERENCES series_entrenamiento(id_serie) ON DELETE CASCADE,
    id_equipamiento BIGINT NOT NULL REFERENCES equipamientos(id_equipamiento),
    identificacion VARCHAR(80),
    configuracion VARCHAR(120) NOT NULL CHECK (btrim(configuracion) <> ''),
    convencion VARCHAR(20) NOT NULL CHECK (convencion IN ('TOTAL','POR_MANCUERNA','POR_LADO','CORPORAL')),
    asistencia_kg NUMERIC(8,2) CHECK (asistencia_kg > 0),
    peso_corporal_kg NUMERIC(5,2) CHECK (peso_corporal_kg > 0 AND peso_corporal_kg <= 500),
    CHECK (identificacion IS NULL OR btrim(identificacion) <> ''),
    CHECK (convencion = 'CORPORAL' OR (asistencia_kg IS NULL AND peso_corporal_kg IS NULL))
);
CREATE INDEX ix_configuraciones_carga_equipo ON configuraciones_carga_serie(id_equipamiento);
