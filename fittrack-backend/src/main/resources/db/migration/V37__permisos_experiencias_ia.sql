DO $permisos$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'fittrack_app_render') THEN
        GRANT SELECT (decision_en, rutina_aceptada), UPDATE (decision_en, rutina_aceptada)
            ON solicitudes_rutina_ia TO fittrack_app_render;
        GRANT SELECT (id_solicitud_ia), INSERT (id_solicitud_ia)
            ON sesiones_entrenamiento TO fittrack_app_render;
        GRANT SELECT, INSERT ON evaluaciones_experiencia_ia TO fittrack_app_render;
        -- SELECT FOR UPDATE for the administrative review also requires UPDATE privilege.
        GRANT UPDATE (revocada_en) ON evaluaciones_experiencia_ia TO fittrack_app_render;
        GRANT INSERT ON evaluaciones_ejercicio_ia TO fittrack_app_render;
        GRANT INSERT, UPDATE ON revisiones_experiencia_ia TO fittrack_app_render;
        GRANT SELECT (id_sesion, id_recomendado) ON revisiones_experiencia_ia TO fittrack_app_render;
        GRANT SELECT ON experiencias_ia_autorizadas TO fittrack_app_render;
    END IF;
END;
$permisos$;
