-- Existing height ranges describe recommended fit. Safety limits must be documented separately.
ALTER TABLE ajustes_ergonomicos_equipo
    ADD COLUMN estatura_segura_min_cm NUMERIC(5,2),
    ADD COLUMN estatura_segura_max_cm NUMERIC(5,2),
    ADD COLUMN estatura_ajustada_min_cm NUMERIC(5,2),
    ADD COLUMN estatura_ajustada_max_cm NUMERIC(5,2),
    ADD COLUMN ajuste_estatura_es TEXT,
    ADD COLUMN ajuste_estatura_en TEXT,
    ADD CONSTRAINT estatura_limite_seguridad_valido CHECK (
        (estatura_segura_min_cm IS NULL OR estatura_segura_min_cm BETWEEN 50 AND 300)
        AND (estatura_segura_max_cm IS NULL OR estatura_segura_max_cm BETWEEN 50 AND 300)
        AND (estatura_segura_min_cm <= estatura_segura_max_cm)
    ),
    ADD CONSTRAINT ajuste_estatura_documentado CHECK (
        (estatura_ajustada_min_cm IS NULL AND estatura_ajustada_max_cm IS NULL
            AND ajuste_estatura_es IS NULL AND ajuste_estatura_en IS NULL)
        OR (estatura_ajustada_min_cm IS NOT NULL AND estatura_ajustada_max_cm IS NOT NULL
            AND estatura_ajustada_min_cm >= 50 AND estatura_ajustada_max_cm <= 300
            AND estatura_ajustada_min_cm <= estatura_ajustada_max_cm
            AND ajuste_estatura_es IS NOT NULL AND btrim(ajuste_estatura_es) <> ''
            AND ajuste_estatura_en IS NOT NULL AND btrim(ajuste_estatura_en) <> '')
    );
