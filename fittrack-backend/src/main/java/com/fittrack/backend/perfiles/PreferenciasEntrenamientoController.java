package com.fittrack.backend.perfiles;

import com.fittrack.backend.usuarios.LoginResponse.UsuarioResumen;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/perfil/web/entrenamiento")
public class PreferenciasEntrenamientoController {
    private final JdbcTemplate db;

    public PreferenciasEntrenamientoController(JdbcTemplate db) { this.db = db; }

    public record Preferencias(@NotNull Boolean inicioGradual, @NotNull Boolean limitarEquipo,
            @NotNull @Size(max=40) List<@NotNull @Positive Long> equipos) {}

    @GetMapping
    public Preferencias consultar(@AuthenticationPrincipal UsuarioResumen usuario) {
        return db.query("""
                SELECT inicio_gradual,limitar_equipo,equipos FROM preferencias_entrenamiento_web WHERE id_usuario=?
                """, (r,i) -> new Preferencias(r.getBoolean(1),r.getBoolean(2),Arrays.asList((Long[])r.getArray(3).getArray())),
                usuario.idUsuario()).stream().findFirst().orElse(new Preferencias(false,false,List.of()));
    }

    @PutMapping
    public Preferencias guardar(@AuthenticationPrincipal UsuarioResumen usuario, @Valid @RequestBody Preferencias entrada) {
        var equipos = entrada.limitarEquipo() ? entrada.equipos().stream().distinct().toList() : List.<Long>of();
        var ids = equipos.toArray(Long[]::new);
        int guardados = db.update("""
                INSERT INTO preferencias_entrenamiento_web(id_usuario,inicio_gradual,limitar_equipo,equipos)
                SELECT ?,?,?,?::bigint[]
                WHERE NOT EXISTS (SELECT 1 FROM unnest(?::bigint[]) AS elegido(id)
                    WHERE NOT EXISTS (SELECT 1 FROM equipamientos e WHERE e.id_equipamiento=elegido.id))
                ON CONFLICT(id_usuario) DO UPDATE SET inicio_gradual=excluded.inicio_gradual,
                    limitar_equipo=excluded.limitar_equipo,equipos=excluded.equipos
                """, usuario.idUsuario(),entrada.inicioGradual(),entrada.limitarEquipo(),ids,ids);
        if (guardados == 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Equipamiento desconocido.");
        return new Preferencias(entrada.inicioGradual(),entrada.limitarEquipo(),equipos);
    }
}
