-- No se elige ni archiva silenciosamente un plan existente en caso de conflicto.
CREATE UNIQUE INDEX uq_plan_activo_usuario ON planes_entrenamiento(id_usuario) WHERE estado='ACTIVO';
CREATE UNIQUE INDEX uq_sesion_en_progreso_usuario ON sesiones_entrenamiento(id_usuario) WHERE estado='EN_PROGRESO';
CREATE INDEX ix_rutinas_usuario_activas ON rutinas(id_usuario,id_rutina) WHERE activa;
CREATE INDEX ix_sesion_ejercicios_sesion ON sesion_ejercicios(id_sesion,orden_ejercicio);
-- Los objetivos de la sesión sobreviven a ediciones/archivo de la plantilla.
ALTER TABLE sesion_ejercicios
 ADD COLUMN series_programadas SMALLINT,
 ADD COLUMN repeticiones_min SMALLINT,
 ADD COLUMN repeticiones_max SMALLINT,
 ADD COLUMN descanso_segundos SMALLINT,
 ADD COLUMN unidad_programada VARCHAR(2),
 ADD CONSTRAINT chk_snapshot_series CHECK (series_programadas IS NULL OR series_programadas>0),
 ADD CONSTRAINT chk_snapshot_reps CHECK ((repeticiones_min IS NULL OR repeticiones_min>0) AND (repeticiones_max IS NULL OR repeticiones_max>=repeticiones_min)),
 ADD CONSTRAINT chk_snapshot_descanso CHECK (descanso_segundos IS NULL OR descanso_segundos>=0),
 ADD CONSTRAINT chk_snapshot_unidad CHECK (unidad_programada IS NULL OR unidad_programada IN ('KG','LB'));
