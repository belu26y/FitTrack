package com.fittrack.backend.usuarios;

import java.time.OffsetDateTime;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/admin/usuarios")
public class AdminUsuariosController {
    private final JdbcTemplate db;
    private final long principalId;

    public AdminUsuariosController(JdbcTemplate db,
            @Value("${FITTRACK_ADMIN_PRINCIPAL_ID:0}") long principalId) {
        this.db = db;
        this.principalId = principalId;
    }

    record UsuarioAdmin(long id, String nombre, String correo, String rol, String estado,
                        boolean correoVerificado, OffsetDateTime fechaRegistro) {}
    record Pagina(List<UsuarioAdmin> usuarios, boolean hayMas, long total) {}
    record Cambio(@NotNull Boolean suspender) {}

    @GetMapping
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ResponseEntity<Pagina> listar(@RequestParam(defaultValue = "") String buscar,
                                        @RequestParam(defaultValue = "0") int pagina) {
        if (pagina < 0 || buscar.length() > 150) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        int tamano = 20;
        String filtro = buscar.strip();
        String consulta = """
            FROM usuarios u JOIN roles r USING (id_rol) LEFT JOIN perfiles p USING (id_usuario)
            CROSS JOIN LATERAL (SELECT
                regexp_replace(lower(normalize(coalesce(nullif(btrim(p.nombre),''),u.correo), NFD)), U&'[\\0300-\\036F]', '', 'g') AS nombre_orden,
                regexp_replace(lower(normalize(u.correo, NFD)), U&'[\\0300-\\036F]', '', 'g') AS correo_orden,
                regexp_replace(lower(normalize(?::text, NFD)), U&'[\\0300-\\036F]', '', 'g') AS filtro
            ) busqueda
            WHERE (strpos(nombre_orden, filtro) > 0 OR strpos(correo_orden, filtro) > 0)
            """;
        long total = db.queryForObject("SELECT count(*) " + consulta, Long.class, filtro);
        long offset = (long) pagina * tamano;
        var resultados = db.query("""
            SELECT u.id_usuario,p.nombre,u.correo,r.nombre AS rol,u.estado,u.correo_verificado,u.fecha_creacion
            """ + consulta + """
            ORDER BY nombre_orden COLLATE "C", correo_orden COLLATE "C", u.id_usuario LIMIT ? OFFSET ?
            """, (rs, row) -> new UsuarioAdmin(rs.getLong("id_usuario"), rs.getString("nombre"), rs.getString("correo"),
                rs.getString("rol"), rs.getString("estado"), rs.getBoolean("correo_verificado"),
                rs.getObject("fecha_creacion", OffsetDateTime.class)), filtro, tamano, offset);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Pagina(resultados, offset + resultados.size() < total, total));
    }

    @PatchMapping("/{id}/estado")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void cambiar(@AuthenticationPrincipal LoginResponse.UsuarioResumen actor, @PathVariable long id,
                        @Valid @RequestBody Cambio cambio) {
        // Serializa cambios de estado administrativo y verifica de nuevo al actor bajo ese bloqueo.
        Long rol = db.queryForObject("SELECT id_rol FROM roles WHERE nombre='ADMINISTRADOR' FOR UPDATE", Long.class);
        boolean autorizado = Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM usuarios u JOIN roles r USING(id_rol)
                          WHERE u.id_usuario=? AND r.id_rol=? AND r.activo AND u.estado='ACTIVO' AND u.correo_verificado)
            """, Boolean.class, actor.idUsuario(), rol));
        if (!autorizado) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (cambio.suspender() && (actor.idUsuario() == id || id == principalId))
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        if (cambio.suspender() && Boolean.TRUE.equals(db.queryForObject("SELECT EXISTS(SELECT 1 FROM usuarios WHERE id_usuario=? AND id_rol=?)", Boolean.class, id, rol)))
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        String anterior = db.query("SELECT estado FROM usuarios WHERE id_usuario=? FOR UPDATE",
                (rs, n) -> rs.getString(1), id).stream().findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String nuevo = cambio.suspender() ? "INACTIVO" : "ACTIVO";
        if (nuevo.equals(anterior)) return;
        if (!anterior.equals(cambio.suspender() ? "ACTIVO" : "INACTIVO"))
            throw new ResponseStatusException(HttpStatus.CONFLICT);
        // El actor es un administrador activo verificado y no puede suspenderse a sí mismo.
        db.update("UPDATE usuarios SET estado=?,version_acceso=version_acceso+1 WHERE id_usuario=?", nuevo, id);
        revocarSesiones(id);
        db.update("UPDATE tokens_recuperacion_contrasena SET fecha_invalidacion=now() WHERE id_usuario=? AND fecha_invalidacion IS NULL AND fecha_utilizacion IS NULL", id);
        db.update("INSERT INTO auditoria_administrativa(id_administrador,id_usuario,estado_anterior,estado_nuevo) VALUES (?,?,?,?)",
                actor.idUsuario(), id, anterior, nuevo);
    }

    private void revocarSesiones(long id) {
        db.update("UPDATE sesiones_usuario SET fecha_revocacion=now() WHERE id_usuario=? AND fecha_revocacion IS NULL", id);
    }
}
