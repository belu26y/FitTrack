ALTER TABLE sesiones_entrenamiento ADD COLUMN zona_entrenamiento VARCHAR(80);

ALTER TABLE notificaciones ADD COLUMN inicio_racha_recuperacion DATE;
ALTER TABLE notificaciones ADD CONSTRAINT chk_notificaciones_racha_recuperacion CHECK (
    inicio_racha_recuperacion IS NULL OR (tipo = 'RECORDATORIO' AND canal = 'WEB')
);
CREATE UNIQUE INDEX uq_notificacion_recuperacion_racha
    ON notificaciones(id_usuario, inicio_racha_recuperacion)
    WHERE inicio_racha_recuperacion IS NOT NULL;

CREATE TABLE preferencias_notificaciones_web (
    id_usuario BIGINT PRIMARY KEY REFERENCES usuarios(id_usuario) ON DELETE CASCADE,
    recuperacion BOOLEAN NOT NULL
);
