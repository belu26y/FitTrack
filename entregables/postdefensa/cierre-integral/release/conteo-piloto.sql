-- Solo lectura. Ejecutar por personal autorizado en el esquema de revisión.
BEGIN READ ONLY;
SELECT count(*) AS ejercicios_con_permiso_vigente,
       count(*) FILTER (WHERE revision = 'PENDIENTE') AS pendientes,
       count(*) FILTER (WHERE revision = 'ACEPTADO') AS aceptados,
       count(*) FILTER (WHERE revision = 'ACEPTADO' AND predictores IS NOT NULL
                        AND ejecucion = 'REALIZADO') AS preseleccion_exportacion
FROM experiencias_ia_autorizadas;
COMMIT;
