ALTER TABLE perfiles
    ADD COLUMN apellidos VARCHAR(100),
    ADD COLUMN nombre_usuario VARCHAR(30),
    ADD COLUMN genero VARCHAR(20),
    ADD CONSTRAINT chk_perfiles_nombre_usuario
        CHECK (nombre_usuario IS NULL OR nombre_usuario ~ '^[A-Za-z0-9_]{3,30}$'),
    ADD CONSTRAINT chk_perfiles_genero
        CHECK (genero IS NULL OR genero IN ('NO_ESPECIFICADO', 'MUJER', 'HOMBRE', 'NO_BINARIO', 'OTRO'));

CREATE UNIQUE INDEX uq_perfiles_nombre_usuario_ci ON perfiles (LOWER(nombre_usuario));

-- La prioridad 1 activa representa el único objetivo principal; 2–5 siguen disponibles.
CREATE UNIQUE INDEX uq_usuario_objetivo_principal ON usuarios_objetivos (id_usuario)
    WHERE activo = TRUE AND prioridad = 1;

CREATE INDEX idx_mediciones_usuario_reciente ON mediciones_corporales
    (id_usuario, fecha_medicion DESC, id_medicion DESC);

-- Nombres estables usados como claves de traducción, sin lógica de entrenamiento.
INSERT INTO objetivos (nombre, descripcion) VALUES
    ('GANAR_MASA_MUSCULAR', 'Ganar masa muscular'),
    ('AUMENTAR_FUERZA', 'Aumentar fuerza'),
    ('PERDER_PESO', 'Perder peso'),
    ('MEJORAR_CONDICION', 'Mejorar condición física'),
    ('MANTENER_ACTIVIDAD', 'Mantener actividad y condición física')
ON CONFLICT (nombre) DO NOTHING;
