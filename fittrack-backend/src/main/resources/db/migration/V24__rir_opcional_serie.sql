-- Optional self-reported effort. No inferred values or historical backfill.
ALTER TABLE series_entrenamiento ADD COLUMN rir SMALLINT;
ALTER TABLE series_entrenamiento ADD CONSTRAINT chk_series_rir CHECK (rir BETWEEN 0 AND 10);
