-- Scope manufacturer data to the corresponding exercise and equipment model.
ALTER TABLE ajustes_ergonomicos_equipo ADD COLUMN id_ejercicio BIGINT REFERENCES ejercicios(id_ejercicio);

-- Force USA lists 5 ft 2 in to 6 ft 4 in for the 2026 model. 1 inch = 2.54 cm.
INSERT INTO ajustes_ergonomicos_equipo
    (id_equipamiento, identificacion, estatura_min_cm, estatura_max_cm, fuente, id_ejercicio)
SELECT q.id_equipamiento, 'force usa compact leg press & hack squat 2026', 157.48, 193.04,
       'https://www.forceusa.com/products/compact-leg-press-hack-squat-2026', e.id_ejercicio
FROM ejercicios e JOIN ejercicios_equipamientos q USING(id_ejercicio)
JOIN equipamientos eq USING(id_equipamiento)
WHERE e.codigo_dataset='E035' AND e.es_catalogo_sistema AND eq.codigo='MAQUINA';
