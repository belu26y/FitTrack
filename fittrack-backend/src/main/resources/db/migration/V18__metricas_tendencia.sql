ALTER TABLE analisis_progreso
    DROP CONSTRAINT chk_analisis_progreso_metrica,
    ADD CONSTRAINT chk_analisis_progreso_metrica CHECK (
        metrica IN ('CARGA', 'VOLUMEN', 'FRECUENCIA', 'RENDIMIENTO', 'REPETICIONES', 'DURACION', 'SERIES')
    ),
    DROP CONSTRAINT chk_analisis_progreso_clasificacion,
    ADD CONSTRAINT chk_analisis_progreso_clasificacion CHECK (
        clasificacion IN ('PROGRESO', 'ESTABILIDAD', 'POSIBLE_ESTANCAMIENTO', 'DATOS_INSUFICIENTES')
        OR (metrica = 'FRECUENCIA' AND clasificacion IN ('ADHERENCIA_IRREGULAR', 'ADHERENCIA_REGULAR'))
    );
