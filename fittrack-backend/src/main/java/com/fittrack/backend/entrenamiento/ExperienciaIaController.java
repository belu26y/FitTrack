package com.fittrack.backend.entrenamiento;

import com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@RestController
public class ExperienciaIaController {
    enum Valor { FACIL, ADECUADO, DIFICIL, INCOMODO }
    enum Estado { REVISADO, ACEPTADO, EXCLUIDO }
    enum Prioridad { ALTA, MEDIA, BAJA }
    enum Fundamento { COMPATIBILIDAD_DIRECTA, COMPATIBILIDAD_CON_AJUSTES,
        COMPATIBILIDAD_LIMITADA, EVIDENCIA_INSUFICIENTE }

    record Evaluacion(@Min(1) @Max(5) Integer estrellas, boolean autorizar,
                      @NotNull @Size(max=50) Map<@Positive Long,@NotNull Valor> ejercicios) {}
    record Revision(@NotNull Estado estado, Prioridad prioridad, @NotNull Fundamento fundamento) {
        boolean valida() {
            if (estado != Estado.ACEPTADO) return prioridad == null;
            return switch (fundamento) {
                case COMPATIBILIDAD_DIRECTA -> prioridad == Prioridad.ALTA;
                case COMPATIBILIDAD_CON_AJUSTES -> prioridad == Prioridad.MEDIA;
                case COMPATIBILIDAD_LIMITADA -> prioridad == Prioridad.BAJA;
                case EVIDENCIA_INSUFICIENTE -> false;
            };
        }
    }

    private static final String PROPIA = """
        FROM sesiones_entrenamiento s JOIN solicitudes_rutina_ia p
          ON p.id_solicitud=s.id_solicitud_ia AND p.id_usuario=s.id_usuario
        WHERE s.id_sesion=? AND s.id_usuario=? AND s.estado='COMPLETADO'
        """;
    private static final String ETIQUETABLE = """
        CASE WHEN jsonb_typeof(predictores)='object' THEN
          jsonb_exists_all(predictores, ARRAY['OBJETIVO','NIVEL_EXPERIENCIA','GRUPO_MUSCULAR',
            'TIPO_EJERCICIO','DIFICULTAD_EJERCICIO','PATRON_MOVIMIENTO','MODALIDAD','LATERALIDAD','DEMANDA_ESTABILIDAD'])
          AND (SELECT count(*)=9 AND bool_and(jsonb_typeof(value)='string'
            AND regexp_replace(value #>> '{}','^[[:space:]]+|[[:space:]]+$','','g') ~ '^[A-Z][A-Z0-9_]*$')
            FROM jsonb_each(predictores))
          AND modelo ~ '^[a-f0-9]{64}$' AND dataset ~ '^[a-f0-9]{64}$' AND ejecucion='REALIZADO'
        ELSE false END
        """;

    private final JdbcTemplate db;
    private final ObjectMapper json;
    public ExperienciaIaController(JdbcTemplate db, ObjectMapper json) {
        this.db=db;
        this.json=json;
    }

    @GetMapping("/api/v1/sesiones/{id}/evaluacion-ia")
    public Map<String,Object> obtener(@AuthenticationPrincipal UsuarioResumen user, @PathVariable long id) {
        var sesiones = db.queryForList("SELECT s.id_sesion " + PROPIA,id,user.idUsuario());
        if (sesiones.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var ejercicios = db.queryForList("""
            SELECT (e.item->>'idEjercicio')::bigint AS id, e.item->>'nombre' AS nombre,
                   actual.nombre_realizado_snapshot AS realizado, actual.es_sustitucion AS sustitucion
            FROM (SELECT p.resultado_generado AS resultado,s.id_sesion
            """ + PROPIA + """
            ) seleccion CROSS JOIN LATERAL jsonb_array_elements(resultado #> '{rutina,ejercicios}') e(item)
            LEFT JOIN LATERAL (
              SELECT nombre_realizado_snapshot,es_sustitucion
              FROM sesion_ejercicios se WHERE se.id_sesion=seleccion.id_sesion
                AND se.id_ejercicio_planificado=(e.item->>'idEjercicio')::bigint
              ORDER BY se.orden_ejercicio,se.id_sesion_ejercicio LIMIT 1
            ) actual ON true
            """,id,user.idUsuario());
        boolean registrada = Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM evaluaciones_experiencia_ia WHERE id_sesion=?)
            """,Boolean.class,id));
        return Map.of("registrada",registrada,"ejercicios",ejercicios);
    }

    @PutMapping("/api/v1/sesiones/{id}/evaluacion-ia")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void guardar(@AuthenticationPrincipal UsuarioResumen user, @PathVariable long id,
                        @Valid @RequestBody Evaluacion evaluacion) {
        if (evaluacion.estrellas()==null && evaluacion.ejercicios().isEmpty())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        bloquearCuenta(user.idUsuario());
        var original = db.queryForList("SELECT (p.resultado_generado #> '{rutina,ejercicios}')::text AS original "
            + PROPIA,id,user.idUsuario());
        if (original.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (Boolean.TRUE.equals(db.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM evaluaciones_experiencia_ia WHERE id_sesion=?)",Boolean.class,id))) return;
        var ids = new java.util.HashSet<Long>();
        json.readTree((String)original.getFirst().get("original"))
            .forEach(e -> ids.add(e.path("idEjercicio").asLong()));
        if (!ids.containsAll(evaluacion.ejercicios().keySet())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        db.update("""
            INSERT INTO evaluaciones_experiencia_ia(id_sesion,estrellas,autorizada_en)
            VALUES (?,?,CASE WHEN ? THEN CURRENT_TIMESTAMP END)
            """,id,evaluacion.estrellas(),evaluacion.autorizar());
        evaluacion.ejercicios().forEach((ejercicio,valor) -> db.update("""
            INSERT INTO evaluaciones_ejercicio_ia(id_sesion,id_recomendado,valor) VALUES (?,?,?)
            """,id,ejercicio,valor.name()));
    }

    @DeleteMapping("/api/v1/experiencias-ia/consentimiento")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void revocar(@AuthenticationPrincipal UsuarioResumen user) {
        bloquearCuenta(user.idUsuario());
        db.update("""
            UPDATE evaluaciones_experiencia_ia ev SET revocada_en=CURRENT_TIMESTAMP
            FROM sesiones_entrenamiento s WHERE s.id_sesion=ev.id_sesion AND s.id_usuario=?
              AND ev.autorizada_en IS NOT NULL AND ev.revocada_en IS NULL
            """,user.idUsuario());
    }

    @GetMapping("/api/v1/admin/experiencias-ia")
    public Object listar(@RequestParam(defaultValue="0") @Min(0) int pagina) {
        return db.queryForList("""
            SELECT id_sesion,id_recomendado,recomendada_en,ejercicio,modelo,dataset,ejecucion,id_realizado,
                   predictores->>'OBJETIVO' AS objetivo,predictores->>'NIVEL_EXPERIENCIA' AS nivel,
            """ + ETIQUETABLE + """
                   AS etiquetable,
                   dosis_original,dosis_planificada,series_registradas,conservado_al_guardar,estrellas,valor,revision,prioridad,fundamento
            FROM experiencias_ia_autorizadas
            ORDER BY id_sesion DESC,id_recomendado LIMIT 30 OFFSET ?
            """,30L*pagina);
    }

    @PutMapping("/api/v1/admin/experiencias-ia/{sesion}/{ejercicio}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void revisar(@AuthenticationPrincipal UsuarioResumen admin, @PathVariable long sesion,
                        @PathVariable long ejercicio, @Valid @RequestBody Revision revision) {
        if (!revision.valida()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        if (db.queryForList("SELECT id_sesion FROM evaluaciones_experiencia_ia WHERE id_sesion=? FOR UPDATE",sesion).isEmpty())
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        var disponible = db.queryForList("""
            SELECT
            """ + ETIQUETABLE + """
            AS etiquetable
            FROM experiencias_ia_autorizadas WHERE id_sesion=? AND id_recomendado=?
            """,sesion,ejercicio);
        if (disponible.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (revision.estado()==Estado.ACEPTADO && !Boolean.TRUE.equals(disponible.getFirst().get("etiquetable")))
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT);
        db.update("""
            INSERT INTO revisiones_experiencia_ia(id_sesion,id_recomendado,id_revisor,estado,prioridad,fundamento)
            VALUES (?,?,?,?,?,?) ON CONFLICT (id_sesion,id_recomendado) DO UPDATE SET
                id_revisor=excluded.id_revisor,estado=excluded.estado,prioridad=excluded.prioridad,
                fundamento=excluded.fundamento,revisada_en=CURRENT_TIMESTAMP
            """,sesion,ejercicio,admin.idUsuario(),revision.estado().name(),
            revision.prioridad()==null?null:revision.prioridad().name(),revision.fundamento().name());
    }

    private void bloquearCuenta(long id) {
        db.queryForObject("SELECT id_usuario FROM usuarios WHERE id_usuario=? FOR UPDATE",Long.class,id);
    }
}
