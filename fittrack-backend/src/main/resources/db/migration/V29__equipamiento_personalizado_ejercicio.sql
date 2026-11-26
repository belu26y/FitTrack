ALTER TABLE ejercicios_equipamientos
    ADD COLUMN nombre_personalizado VARCHAR(100),
    ADD CONSTRAINT chk_equipamiento_personalizado_nombre
        CHECK (nombre_personalizado IS NULL OR
               (nombre_personalizado <> '' AND nombre_personalizado = btrim(nombre_personalizado)));
