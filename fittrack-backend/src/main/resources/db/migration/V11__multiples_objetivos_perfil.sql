DROP INDEX uq_usuario_objetivo_principal;

-- Conservar las filas históricas y una selección activa por objetivo de catálogo.
WITH repetidos AS (
    SELECT id_usuario_objetivo,
           ROW_NUMBER() OVER (
               PARTITION BY id_usuario, id_objetivo ORDER BY id_usuario_objetivo
           ) AS posicion
    FROM usuarios_objetivos
    WHERE activo = TRUE AND id_objetivo IS NOT NULL
)
UPDATE usuarios_objetivos u
SET activo = FALSE, fecha_fin = GREATEST(CURRENT_DATE, u.fecha_inicio)
FROM repetidos r
WHERE u.id_usuario_objetivo = r.id_usuario_objetivo AND r.posicion > 1;

CREATE UNIQUE INDEX uq_usuario_objetivo_activo
    ON usuarios_objetivos (id_usuario, id_objetivo)
    WHERE activo = TRUE AND id_objetivo IS NOT NULL;
