ALTER TABLE ejercicios_multimedia DROP CONSTRAINT chk_multimedia_tipo;
ALTER TABLE ejercicios_multimedia ADD CONSTRAINT chk_multimedia_tipo
 CHECK (tipo IN ('IMAGEN', 'GIF', 'VIDEO'));
