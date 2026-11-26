package com.fittrack.backend.usuarios;

import java.time.*;
import java.util.List;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/admin/dashboard")
public class AdminDashboardController {
    private final JdbcTemplate db;

    public AdminDashboardController(JdbcTemplate db) { this.db = db; }

    record Serie(LocalDate fecha, long registros, long entrenamientos) {}
    record Resumen(long usuarios, long activos30, long entrenamientos, long propuestas,
                   long rutinasManuales, long rutinasIa, LocalDate desde, LocalDate hasta, List<Serie> serie) {}

    @GetMapping
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ResponseEntity<Resumen> dashboard(@RequestParam(defaultValue = "6m") String periodo,
                                              @RequestParam(defaultValue = "America/La_Paz") String zona) {
        ZoneId zone;
        try {
            zone = ZoneId.of(zona);
            if (!ZoneId.getAvailableZoneIds().contains(zona)) throw new DateTimeException("Se requiere una zona regional.");
        }
        catch (DateTimeException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Zona horaria inválida."); }
        var now = ZonedDateTime.now(zone);
        LocalDate today = now.toLocalDate(), activeFrom = today.minusDays(29);
        LocalDate from = switch (periodo) {
            case "30d" -> activeFrom;
            case "6m" -> today.withDayOfMonth(1).minusMonths(5);
            case "12m" -> today.withDayOfMonth(1).minusMonths(11);
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Período inválido.");
        };
        String bucket = periodo.equals("30d") ? "day" : "month";
        String step = periodo.equals("30d") ? "1 day" : "1 month";
        var start = from.atStartOfDay(zone).toOffsetDateTime();
        var end = now.toOffsetDateTime();
        var activeStart = activeFrom.atStartOfDay(zone).toOffsetDateTime();
        long users = db.queryForObject("SELECT count(*) FROM usuarios", Long.class);
        long active = db.queryForObject("""
            SELECT count(*) FROM (
              SELECT id_usuario FROM sesiones_usuario WHERE fecha_creacion BETWEEN ? AND ?
              UNION SELECT id_usuario FROM sesiones_entrenamiento WHERE hora_inicio BETWEEN ? AND ? OR hora_fin BETWEEN ? AND ?
            ) actividad
            """, Long.class, activeStart, end, activeStart, end, activeStart, end);
        long proposals = db.queryForObject("""
            SELECT count(*) FROM solicitudes_rutina_ia
            WHERE estado='GENERADA' AND resultado_generado IS NOT NULL AND fecha_finalizacion BETWEEN ? AND ?
            """, Long.class, start, end);
        // El flujo de IA guarda mediante el servicio de rutinas y registra el origen en la solicitud.
        var routines = db.queryForObject("""
            SELECT count(*) FILTER (WHERE NOT ia), count(*) FILTER (WHERE ia)
            FROM (
              SELECT r.tipo_rutina='IA' OR r.id_rutina IN (
                SELECT id_rutina_guardada FROM solicitudes_rutina_ia
                WHERE decision_usuario='GUARDADA' AND id_rutina_guardada IS NOT NULL
              ) AS ia FROM rutinas r WHERE r.fecha_creacion BETWEEN ? AND ?
            ) guardadas
            """, (rs, n) -> new long[]{rs.getLong(1), rs.getLong(2)}, start, end);
        var series = db.query("""
            WITH eventos AS (
              SELECT date_trunc(?, fecha_creacion AT TIME ZONE ?)::date AS fecha, true AS registro
              FROM usuarios WHERE fecha_creacion BETWEEN ? AND ?
              UNION ALL
              SELECT date_trunc(?, hora_fin AT TIME ZONE ?)::date, false
              FROM sesiones_entrenamiento WHERE estado='COMPLETADO' AND hora_fin BETWEEN ? AND ?
            ), agregados AS (
              SELECT fecha, count(*) FILTER (WHERE registro) AS registros,
                     count(*) FILTER (WHERE NOT registro) AS entrenamientos FROM eventos GROUP BY fecha
            )
            SELECT tramo::date, coalesce(registros,0), coalesce(entrenamientos,0)
            FROM generate_series(?::date::timestamp, ?::date::timestamp, ?::interval) tramo
            LEFT JOIN agregados ON fecha=tramo::date ORDER BY tramo
            """, (rs, n) -> new Serie(rs.getObject(1, LocalDate.class), rs.getLong(2), rs.getLong(3)),
            bucket, zona, start, end, bucket, zona, start, end, from, today, step);
        long completed = series.stream().mapToLong(Serie::entrenamientos).sum();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Resumen(users, active, completed, proposals, routines[0], routines[1], from, today, series));
    }
}
