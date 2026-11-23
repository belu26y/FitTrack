ALTER TABLE ajustes_ergonomicos_equipo ADD COLUMN peso_usuario_max_kg NUMERIC(5,2)
    CHECK (peso_usuario_max_kg > 0);

-- Use the published metric limits for this specific model and movement.
INSERT INTO ajustes_ergonomicos_equipo (id_equipamiento, identificacion, estatura_min_cm,
    estatura_max_cm, fuente, id_ejercicio, peso_usuario_max_kg)
SELECT id_equipamiento, 'force usa compact leg press & hack squat 2027', 152, 203,
    'https://www.forceusa.com/products/compact-leg-press-hack-squat', id_ejercicio, 145
FROM ajustes_ergonomicos_equipo
WHERE identificacion='force usa compact leg press & hack squat 2026';
