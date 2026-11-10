-- La fila existente conserva el tramo inicial; los descensos se normalizan sin duplicarlo.
CREATE TABLE serie_segmentos (
 id_segmento BIGSERIAL PRIMARY KEY,
 id_serie BIGINT NOT NULL REFERENCES series_entrenamiento(id_serie) ON DELETE CASCADE,
 orden SMALLINT NOT NULL CHECK (orden BETWEEN 2 AND 64),
 repeticiones SMALLINT CHECK (repeticiones>0),
 carga NUMERIC(8,2) CHECK (carga>=0),
 unidad_carga VARCHAR(2) CHECK (unidad_carga IN ('KG','LB')),
 carga_kg_normalizada NUMERIC(8,2) CHECK (carga_kg_normalizada>=0),
 duracion_segundos INTEGER CHECK (duracion_segundos>0),
 notas VARCHAR(300),
 UNIQUE(id_serie,orden),
 CHECK ((carga IS NULL)=(unidad_carga IS NULL)),
 CHECK (repeticiones IS NOT NULL OR COALESCE(carga,0)>0 OR duracion_segundos IS NOT NULL)
);
ALTER TABLE sesion_ejercicios ADD COLUMN series_adicionales SMALLINT NOT NULL DEFAULT 0 CHECK (series_adicionales BETWEEN 0 AND 200);
-- Una única fuente de tramos para métricas: serie normal y dropsets se cuentan una sola vez.
CREATE VIEW serie_tramos AS
 SELECT id_serie,id_sesion_ejercicio,1::smallint AS orden,repeticiones,carga,unidad_carga,carga_kg_normalizada,duracion_segundos
 FROM series_entrenamiento
 UNION ALL
 SELECT d.id_serie,s.id_sesion_ejercicio,d.orden,d.repeticiones,d.carga,d.unidad_carga,d.carga_kg_normalizada,d.duracion_segundos
 FROM serie_segmentos d JOIN series_entrenamiento s USING(id_serie);
