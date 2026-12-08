package com.fittrack.backend.usuarios;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
class RegistroActividad {
    private static final ZoneId LA_PAZ = ZoneId.of("America/La_Paz");
    private final JdbcClient db;

    RegistroActividad(JdbcTemplate jdbc) { this.db = JdbcClient.create(jdbc); }

    void guardar(Long usuario, String categoria, String accion, String resultado) {
        try {
            db.sql("""
                INSERT INTO registro_actividad (id_usuario,categoria,accion,resultado)
                VALUES (:usuario,:categoria,:accion,:resultado)
                """).param("usuario", usuario, java.sql.Types.BIGINT)
                .param("categoria", categoria).param("accion", accion).param("resultado", resultado).update();
        } catch (DataAccessException ex) {
            LoggerFactory.getLogger(RegistroActividad.class).warn("No se pudo persistir un evento de actividad.");
        }
    }

    record Evento(String id, String fecha, String usuarioNombre, String categoria, String accion, String resultado) {}
    record Pagina(List<Evento> eventos, boolean hayMas) {}

    Pagina consultar(String usuario, String categoria, String resultado, LocalDate desde, LocalDate hasta, int pagina) {
        var eventos = db.sql("""
            WITH eventos AS (
                SELECT 'ACT-' || id AS id, fecha, id_usuario, categoria, accion, resultado
                FROM registro_actividad
                UNION ALL
                SELECT 'CAT-' || id, fecha, id_administrador, 'CATALOGO', accion, 'CORRECTO'
                FROM auditoria_catalogo_general
                UNION ALL
                SELECT 'CTA-' || id, fecha, id_administrador, 'ADMINISTRACION',
                    CASE WHEN estado_nuevo <> 'ACTIVO' THEN 'BLOQUEAR_CUENTA' ELSE 'DESBLOQUEAR_CUENTA' END,
                    'CORRECTO'
                FROM auditoria_administrativa
                UNION ALL
                SELECT 'AYU-' || id, fecha, id_administrador, 'SOPORTE', 'ACTUALIZAR_SOLICITUD', 'CORRECTO'
                FROM atencion_solicitudes_ayuda
            )
            SELECT e.id, e.fecha, e.categoria, e.accion, e.resultado,
                COALESCE(NULLIF(n.nombre, ''), NULLIF(BTRIM(p.nombre_usuario), ''), NULLIF(BTRIM(u.correo), '')) AS usuario_nombre
            FROM eventos e
            LEFT JOIN usuarios u ON u.id_usuario = e.id_usuario
            LEFT JOIN perfiles p ON p.id_usuario = u.id_usuario
            CROSS JOIN LATERAL (SELECT BTRIM(CONCAT_WS(' ', NULLIF(BTRIM(p.nombre), ''), NULLIF(BTRIM(p.apellidos), ''))) AS nombre) n
            WHERE (:usuario = '' OR EXISTS (
                SELECT 1 FROM (VALUES (n.nombre), (p.nombre_usuario), (u.correo)) AS campo(valor)
                WHERE STRPOS(
                    regexp_replace(lower(normalize(campo.valor, NFD)), U&'[\\0300-\\036F]', '', 'g'),
                    regexp_replace(lower(normalize(:usuario, NFD)), U&'[\\0300-\\036F]', '', 'g')
                ) > 0
            ))
                AND (:categoria = '' OR e.categoria = :categoria)
                AND (:resultado = '' OR e.resultado = :resultado)
                AND e.fecha >= COALESCE(:desde, '-infinity'::timestamptz)
                AND e.fecha < COALESCE(:hasta, 'infinity'::timestamptz)
            ORDER BY e.fecha DESC, e.id DESC LIMIT 26 OFFSET :offset
            """).param("usuario", usuario.strip()).param("categoria", categoria).param("resultado", resultado)
            .param("desde", desde == null ? null : desde.atStartOfDay(LA_PAZ).toOffsetDateTime(), java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
            .param("hasta", hasta == null ? null : hasta.plusDays(1).atStartOfDay(LA_PAZ).toOffsetDateTime(), java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
            .param("offset", 25L * pagina)
            .query((r, i) -> new Evento(r.getString("id"), r.getTimestamp("fecha").toInstant().toString(),
                r.getString("usuario_nombre"), r.getString("categoria"), r.getString("accion"),
                r.getString("resultado"))).list();
        return new Pagina(eventos.subList(0, Math.min(25, eventos.size())), eventos.size() > 25);
    }
}
