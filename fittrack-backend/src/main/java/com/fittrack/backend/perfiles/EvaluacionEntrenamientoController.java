package com.fittrack.backend.perfiles;

import com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/perfil/web/evaluacion")
public class EvaluacionEntrenamientoController {
    private final JdbcTemplate db;
    public EvaluacionEntrenamientoController(JdbcTemplate db) { this.db=db; }
    public enum Experiencia { NO_PROBADO, PUEDO, VARIANTE }
    public enum Ajuste { COMPATIBLE, INCOMPATIBLE, DESCONOCIDO }
    public record Equipo(@NotNull @Positive Long idEquipamiento, @NotBlank @Size(max=100) String identificacion,
                         @NotNull Ajuste ajuste) {}
    public record Declaracion(@NotNull @Positive Long idEjercicio, Experiencia experiencia,
                              @NotNull Boolean evitar, @Valid Equipo equipo) {}
    public record Entrada(@NotNull @Size(max=150) List<@NotNull @Valid Declaracion> ejercicios) {}

    @GetMapping
    public Map<String,Object> consultar(@AuthenticationPrincipal UsuarioResumen usuario) {
        var declaraciones=db.query("""
            SELECT id_ejercicio,experiencia,evitar,id_equipamiento,identificacion,ajuste,declarado_en,procedencia
            FROM evaluacion_entrenamiento_web WHERE id_usuario=? ORDER BY id_ejercicio
            """,(r,i)->{
                var fila=new LinkedHashMap<String,Object>();
                fila.put("idEjercicio",r.getLong(1));fila.put("experiencia",r.getString(2));fila.put("evitar",r.getBoolean(3));
                fila.put("equipo",r.getObject(4)==null?null:Map.of("idEquipamiento",r.getLong(4),"identificacion",r.getString(5),"ajuste",r.getString(6)));
                fila.put("declaradoEn",r.getObject(7,java.time.OffsetDateTime.class).toString());fila.put("procedencia",r.getString(8));
                return fila;
            },usuario.idUsuario());
        var catalogo=db.queryForList("""
            SELECT e.id_ejercicio AS id,e.nombre,e.nombre_en AS "nombreEn",
                ARRAY(SELECT q.id_equipamiento FROM ejercicios_equipamientos q JOIN equipamientos t USING(id_equipamiento)
                    WHERE q.id_ejercicio=e.id_ejercicio AND t.codigo IS DISTINCT FROM 'CORPORAL') AS equipos
            FROM ejercicios e WHERE e.activo AND e.es_catalogo_sistema ORDER BY e.nombre
            """);
        // JDBC arrays must be materialized before returning the response.
        for(var e:catalogo) try { e.put("equipos",Arrays.asList((Long[])((java.sql.Array)e.get("equipos")).getArray())); }
        catch(java.sql.SQLException error) { throw new IllegalStateException(error); }
        return Map.of("ejercicios",declaraciones,"catalogo",catalogo);
    }

    @PutMapping @Transactional
    public Map<String,Object> guardar(@AuthenticationPrincipal UsuarioResumen usuario,@Valid @RequestBody Entrada entrada) {
        // Serialize full replacement for this owner; any validation failure rolls back all changes.
        db.queryForObject("SELECT id_usuario FROM usuarios WHERE id_usuario=? FOR UPDATE",Long.class,usuario.idUsuario());
        var ids=new HashSet<Long>();
        var ajustes=new HashMap<String,Ajuste>();
        for(var d:entrada.ejercicios()) {
            if(!ids.add(d.idEjercicio()) || !Boolean.TRUE.equals(db.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM ejercicios WHERE id_ejercicio=? AND activo AND es_catalogo_sistema)",Boolean.class,d.idEjercicio())))
                throw invalid();
            if(d.equipo()!=null) {
                var e=d.equipo();
                if(!Boolean.TRUE.equals(db.queryForObject("""
                    SELECT EXISTS(SELECT 1 FROM ejercicios_equipamientos q JOIN equipamientos t USING(id_equipamiento)
                    WHERE q.id_ejercicio=? AND q.id_equipamiento=? AND t.codigo IS DISTINCT FROM 'CORPORAL')
                    """,Boolean.class,d.idEjercicio(),e.idEquipamiento())))throw invalid();
                String key=e.idEquipamiento()+":"+e.identificacion().strip().toLowerCase(Locale.ROOT);
                var previo=ajustes.putIfAbsent(key,e.ajuste());
                if(previo!=null && previo!=e.ajuste())throw invalid();
            }
        }
        db.update("DELETE FROM evaluacion_entrenamiento_web WHERE id_usuario=?",usuario.idUsuario());
        for(var d:entrada.ejercicios()) {
            var e=d.equipo();
            db.update("""
                INSERT INTO evaluacion_entrenamiento_web(id_usuario,id_ejercicio,experiencia,evitar,id_equipamiento,identificacion,ajuste)
                VALUES (?,?,?,?,?,?,?)
                """,usuario.idUsuario(),d.idEjercicio(),d.experiencia()==null?null:d.experiencia().name(),d.evitar(),
                e==null?null:e.idEquipamiento(),e==null?null:e.identificacion().strip(),e==null?null:e.ajuste().name());
        }
        return consultar(usuario);
    }
    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST,"Evaluación inválida: revisa ejercicios, equipos y declaraciones duplicadas.");
    }
}
