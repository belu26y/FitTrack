ALTER TABLE solicitudes_rutina_ia
    ADD COLUMN decision_en timestamptz,
    ADD COLUMN rutina_aceptada jsonb;

ALTER TABLE sesiones_entrenamiento
    ADD COLUMN id_solicitud_ia bigint REFERENCES solicitudes_rutina_ia(id_solicitud) ON DELETE RESTRICT;

CREATE TABLE evaluaciones_experiencia_ia (
    id_sesion bigint PRIMARY KEY REFERENCES sesiones_entrenamiento(id_sesion) ON DELETE CASCADE,
    estrellas smallint CHECK (estrellas BETWEEN 1 AND 5),
    autorizada_en timestamptz,
    revocada_en timestamptz,
    creada_en timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK (revocada_en IS NULL OR (autorizada_en IS NOT NULL AND revocada_en >= autorizada_en))
);

CREATE TABLE evaluaciones_ejercicio_ia (
    id_sesion bigint NOT NULL REFERENCES evaluaciones_experiencia_ia(id_sesion) ON DELETE CASCADE,
    id_recomendado bigint NOT NULL REFERENCES ejercicios(id_ejercicio),
    valor varchar(20) NOT NULL CHECK (valor IN ('FACIL','ADECUADO','DIFICIL','INCOMODO')),
    PRIMARY KEY (id_sesion,id_recomendado)
);

CREATE TABLE revisiones_experiencia_ia (
    id_sesion bigint NOT NULL REFERENCES evaluaciones_experiencia_ia(id_sesion) ON DELETE CASCADE,
    id_recomendado bigint NOT NULL REFERENCES ejercicios(id_ejercicio),
    id_revisor bigint REFERENCES usuarios(id_usuario) ON DELETE SET NULL,
    estado varchar(24) NOT NULL CHECK (estado IN ('REVISADO','ACEPTADO','EXCLUIDO')),
    prioridad varchar(5) CHECK (prioridad IN ('BAJA','MEDIA','ALTA')),
    fundamento varchar(30) NOT NULL CHECK (fundamento IN
        ('COMPATIBILIDAD_DIRECTA','COMPATIBILIDAD_CON_AJUSTES','COMPATIBILIDAD_LIMITADA','EVIDENCIA_INSUFICIENTE')),
    revisada_en timestamptz NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id_sesion,id_recomendado),
    CHECK ((estado='ACEPTADO' AND
        ((prioridad='ALTA' AND fundamento='COMPATIBILIDAD_DIRECTA')
        OR (prioridad='MEDIA' AND fundamento='COMPATIBILIDAD_CON_AJUSTES')
        OR (prioridad='BAJA' AND fundamento='COMPATIBILIDAD_LIMITADA')) AND prioridad IS NOT NULL)
        OR (estado<>'ACEPTADO' AND prioridad IS NULL))
);

-- No retroactive links: only newly initiated sessions carry id_solicitud_ia.
CREATE VIEW experiencias_ia_autorizadas AS
SELECT s.id_sesion, s.id_usuario, s.id_rutina_origen AS id_rutina, p.id_solicitud, p.fecha_finalizacion AS recomendada_en,
       s.hora_inicio, s.finalizado_en AS completada_en,
       (original.item->>'idEjercicio')::bigint AS id_recomendado,
       original.item->>'nombre' AS ejercicio,
       p.resultado_generado #>> '{ml,version}' AS modelo,
       p.resultado_generado #>> '{ml,datasetSha256}' AS dataset,
       CASE WHEN jsonb_array_length(coalesce(traza.item->'entradasModelo','[]'::jsonb))=1
           THEN traza.item->'entradasModelo'->0 END AS predictores,
       coalesce(plan.etiqueta,'NO_PLANIFICADO') AS ejecucion, plan.id_ejercicio_realizado AS id_realizado,
       jsonb_build_array(original.item->'series',original.item->'repsMin',original.item->'repsMax',original.item->'descanso')::text AS dosis_original,
       plan.dosis AS dosis_planificada, plan.series_registradas,
       EXISTS (SELECT 1 FROM jsonb_array_elements(p.rutina_aceptada->'ejercicios') AS a(item)
           WHERE a.item->>'idEjercicio'=original.item->>'idEjercicio') AS conservado_al_guardar,
       ev.estrellas, opinion.valor, coalesce(rv.estado,'PENDIENTE') AS revision,
       rv.prioridad, rv.fundamento, rv.revisada_en
FROM evaluaciones_experiencia_ia ev
JOIN sesiones_entrenamiento s USING(id_sesion)
JOIN solicitudes_rutina_ia p ON p.id_solicitud=s.id_solicitud_ia AND p.id_usuario=s.id_usuario
CROSS JOIN LATERAL jsonb_array_elements(p.resultado_generado #> '{rutina,ejercicios}') AS original(item)
LEFT JOIN LATERAL (
    SELECT item FROM jsonb_array_elements(p.resultado_generado #> '{ml,trazaRanking}') t(item)
    WHERE item->>'idEjercicio'=original.item->>'idEjercicio' LIMIT 1
) traza ON true
LEFT JOIN LATERAL (
    SELECT CASE WHEN count(*) OVER ()>1 THEN 'AMBIGUO'
        WHEN se.id_ejercicio_realizado<>se.id_ejercicio_planificado THEN 'SUSTITUIDO'
        WHEN NOT EXISTS (SELECT 1 FROM series_entrenamiento st WHERE st.id_sesion_ejercicio=se.id_sesion_ejercicio)
            THEN 'SIN_SERIES'
        ELSE 'REALIZADO' END AS etiqueta, se.id_ejercicio_realizado,
        jsonb_build_array(se.series_programadas,se.repeticiones_min,se.repeticiones_max,se.descanso_segundos)::text AS dosis,
        (SELECT count(*) FROM series_entrenamiento st WHERE st.id_sesion_ejercicio=se.id_sesion_ejercicio) AS series_registradas
    FROM sesion_ejercicios se WHERE se.id_sesion=s.id_sesion
      AND se.id_ejercicio_planificado=(original.item->>'idEjercicio')::bigint
    ORDER BY se.id_sesion_ejercicio LIMIT 1
) plan ON true
LEFT JOIN evaluaciones_ejercicio_ia opinion ON opinion.id_sesion=s.id_sesion AND opinion.id_recomendado=(original.item->>'idEjercicio')::bigint
LEFT JOIN revisiones_experiencia_ia rv ON rv.id_sesion=s.id_sesion AND rv.id_recomendado=(original.item->>'idEjercicio')::bigint
WHERE ev.autorizada_en IS NOT NULL AND ev.revocada_en IS NULL AND s.estado='COMPLETADO';
