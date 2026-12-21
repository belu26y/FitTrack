package com.fittrack.backend.perfiles;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1/perfil/entrenamiento")
public class PerfilEntrenamientoController {
    public enum Antiguedad { MENOS_6, DE_6_A_12, DE_1_A_2, MAS_2 }
    public enum Constancia { CONSTANTE, INTERMITENTE, RETOMANDO, COMENZANDO }
    public enum Lugar { CASA, GIMNASIO, AMBOS }
    public enum Modalidad { MAQUINAS, LIBRES, AMBOS, SIN_PREFERENCIA }
    public enum Variedad { HABITUALES, VARIEDAD, EQUILIBRIO }
    public enum Organizacion { COMPLETO, SUPERIOR_INFERIOR, ESPECIFICO, AUTOMATICA }
    public record Equipo(@NotNull @Size(max=30) List<@NotNull @Positive Long> ids,
                         @Size(max=160) String otro) {}
    public record Configuracion(
        @NotNull Antiguedad antiguedad, @NotNull Constancia constancia, @NotNull Lugar lugar,
        @NotNull @Size(min=1,max=7) Map<DayOfWeek,@NotNull @Min(20) @Max(180) Integer> habitual,
        boolean flexible,
        @NotNull @Size(max=16) Map<LocalDate,@NotNull @Size(max=7) Map<DayOfWeek,@NotNull @Min(20) @Max(180) Integer>> semanas,
        @Valid Equipo casa, @Valid Equipo gimnasio,
        @NotNull @Size(max=15) List<@NotNull @Positive Long> prioridades,
        @NotNull Modalidad modalidad, @NotNull Variedad variedad, @NotNull Organizacion organizacion,
        @NotNull @Size(max=50) List<@NotNull @Positive Long> favoritos,
        @NotNull @Size(max=50) List<@NotNull @Positive Long> evitar,
        @NotNull @Size(max=50) List<@NotNull @Positive Long> desconocidos) {
        public Map<DayOfWeek,Integer> dias(LocalDate fecha) {
            if (!flexible) return habitual;
            return semanas.getOrDefault(fecha.with(DayOfWeek.MONDAY), Map.of());
        }
    }

    private final JdbcTemplate db;
    private final ObjectMapper json;
    public PerfilEntrenamientoController(JdbcTemplate db, ObjectMapper json) {
        this.db = db;
        this.json = json;
    }

    public Configuracion buscar(long usuario) {
        return db.query("SELECT configuracion::text FROM perfil_entrenamiento WHERE id_usuario=?",
                (row, index) -> json.readValue(row.getString(1), Configuracion.class), usuario)
                .stream().findFirst().orElse(null);
    }

    @GetMapping
    public Map<String,Object> consultar(@AuthenticationPrincipal UsuarioResumen usuario) {
        var config = buscar(usuario.idUsuario());
        return config == null ? Map.of("pendiente",true) : Map.of("configuracion", config);
    }

    @PutMapping
    public Map<String,Object> guardar(@AuthenticationPrincipal UsuarioResumen usuario, @Valid @RequestBody Configuracion config) {
        if ((config.lugar()!=Lugar.GIMNASIO && config.casa()==null)
                || (config.lugar()!=Lugar.CASA && config.gimnasio()==null)
                || config.semanas().keySet().stream().anyMatch(fecha -> fecha.getDayOfWeek()!=DayOfWeek.MONDAY))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Revisa el equipamiento y las semanas de disponibilidad.");
        var equipos=new LinkedHashSet<Long>();
        if(config.casa()!=null) equipos.addAll(config.casa().ids());
        if(config.gimnasio()!=null) equipos.addAll(config.gimnasio().ids());
        var ejercicios=new LinkedHashSet<>(config.favoritos());
        ejercicios.addAll(config.evitar());
        ejercicios.addAll(config.desconocidos());
        validar(equipos,"SELECT id_equipamiento FROM equipamientos WHERE activo AND id_equipamiento=ANY(?)");
        validar(Set.copyOf(config.prioridades()),"SELECT id_grupo_muscular FROM grupos_musculares WHERE activo AND es_catalogo_sistema AND id_grupo_muscular=ANY(?)");
        validar(ejercicios,"SELECT id_ejercicio FROM ejercicios WHERE activo AND es_catalogo_sistema AND id_ejercicio=ANY(?)");
        db.update("""
            INSERT INTO perfil_entrenamiento(id_usuario,configuracion) VALUES (?,?::jsonb)
            ON CONFLICT (id_usuario) DO UPDATE SET configuracion=excluded.configuracion
            """, usuario.idUsuario(), json.writeValueAsString(config));
        return Map.of("configuracion",config);
    }

    private void validar(Set<Long> ids,String sql) {
        if(!ids.isEmpty() && db.queryForList(sql,Long.class,(Object)ids.toArray(Long[]::new)).size()!=ids.size())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"La preferencia incluye elementos fuera del catálogo activo.");
    }
}
