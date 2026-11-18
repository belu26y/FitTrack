-- NULL remains unknown. Zero is an explicit declaration of no assistance.
ALTER TABLE configuraciones_carga_serie
    DROP CONSTRAINT configuraciones_carga_serie_asistencia_kg_check,
    ADD CONSTRAINT configuraciones_carga_serie_asistencia_kg_check CHECK (asistencia_kg >= 0);
