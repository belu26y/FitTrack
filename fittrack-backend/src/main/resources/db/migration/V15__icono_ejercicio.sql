-- NULL conserva la selección automática derivada de músculos/equipamiento.
ALTER TABLE ejercicios ADD COLUMN icono VARCHAR(30),
 ADD CONSTRAINT chk_ejercicios_icono CHECK (icono IS NULL OR icono IN (
 'PECHO','ESPALDA','HOMBROS','BICEPS','TRICEPS','PIERNAS','CUADRICEPS',
 'ISQUIOTIBIALES','GLUTEOS','PANTORRILLAS','CORE','CORPORAL','MANCUERNAS',
 'BARRA','POLEA','MAQUINA','GENERAL'));
