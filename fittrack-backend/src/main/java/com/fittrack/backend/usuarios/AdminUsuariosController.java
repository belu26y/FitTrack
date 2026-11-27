package com.fittrack.backend.usuarios;

import java.time.OffsetDateTime;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
    private final UsuarioRepository usuarios;
    private final LoginService login;
    private final long principalId;

    public AdminUsuariosController(JdbcTemplate db, UsuarioRepository usuarios, LoginService login,
            @Value("${FITTRACK_ADMIN_PRINCIPAL_ID:0}") long principalId) {
        this.db = db;
        this.usuarios = usuarios;
        this.login = login;
        this.principalId = principalId;
    }

    record UsuarioAdmin(long id, String nombre, String correo, String rol, String estado,
                        boolean correoVerificado, OffsetDateTime fechaRegistro) {}
    record Pagina(List<UsuarioAdmin> usuarios, boolean hayMas, long total) {}
    record Cambio(@NotNull Boolean suspender) {}
    record CambioRol(@NotNull Boolean administrador, @NotBlank @Size(max = 256) String contrasena) {
        @Override public String toString() { return "CambioRol[contenido protegido]"; }
    }
    record Permisos(boolean gestionarAdministradores) {}
    record CambioRegistrado(String actor, String cuenta, String rolAnterior, String rolNuevo, OffsetDateTime fecha) {}

    @GetMapping("/permisos")
    public ResponseEntity<Permisos> permisos(@AuthenticationPrincipal LoginResponse.UsuarioResumen actor) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Permisos(esPrincipal(actor)));
    }

    private boolean esPrincipal(LoginResponse.UsuarioResumen actor) {
        return principalId > 0 && actor.idUsuario() == principalId;
    }

    @GetMapping("/historial-roles")
    public ResponseEntity<List<CambioRegistrado>> historial(@AuthenticationPrincipal LoginResponse.UsuarioResumen actor,
                                                              @RequestParam(defaultValue = "0") int pagina) {
        if (!esPrincipal(actor)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (pagina < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(db.query("""
            SELECT a.correo, u.correo, h.estado_anterior, h.estado_nuevo, h.fecha
            FROM auditoria_administrativa h JOIN usuarios a ON a.id_usuario=h.id_administrador
            JOIN usuarios u ON u.id_usuario=h.id_usuario
            WHERE h.estado_nuevo IN ('ADMINISTRADOR','USUARIO')
            ORDER BY h.id DESC LIMIT 21 OFFSET ?
            """, (rs, n) -> new CambioRegistrado(rs.getString(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getObject(5, OffsetDateTime.class)), pagina * 20L));
    }

    @GetMapping
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ResponseEntity<Pagina> listar(@AuthenticationPrincipal LoginResponse.UsuarioResumen actor,
                                        @RequestParam(defaultValue = "") String buscar,
                                        @RequestParam(defaultValue = "0") int pagina,
                                        @RequestParam(defaultValue = "false") boolean gestionar) {
        if (gestionar && !esPrincipal(actor)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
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
            """ + (gestionar ? (filtro.isEmpty() ? " AND r.nombre='ADMINISTRADOR'" :
                " AND (r.nombre='ADMINISTRADOR' OR (r.nombre='USUARIO' AND u.correo_verificado AND u.estado='ACTIVO'))") : "");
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

    @PatchMapping("/{id}/rol")
    @Transactional
    public ResponseEntity<Void> cambiarRol(@AuthenticationPrincipal LoginResponse.UsuarioResumen actor,
            @PathVariable long id, @Valid @RequestBody CambioRol cambio) {
        if (!esPrincipal(actor)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        if (id == principalId) throw new ResponseStatusException(HttpStatus.CONFLICT);
        db.queryForObject("SELECT id_rol FROM roles WHERE nombre='ADMINISTRADOR' AND activo FOR UPDATE", Long.class);
        var cuentaPrincipal = usuarios.findByIdForUpdate(principalId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        if (cuentaPrincipal.getRol() == null || !"ADMINISTRADOR".equals(cuentaPrincipal.getRol().getNombre())
                || cuentaPrincipal.getEstado() != EstadoUsuario.ACTIVO || !cuentaPrincipal.isCorreoVerificado())
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        try {
            login.confirmarContrasena(cuentaPrincipal, cambio.contrasena(), OffsetDateTime.now());
        } catch (ResponseStatusException ex) {
            // Conserva el contador de intentos sin disparar la renovación automática del cliente.
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        String anterior = cambio.administrador() ? "USUARIO" : "ADMINISTRADOR";
        String nuevo = cambio.administrador() ? "ADMINISTRADOR" : "USUARIO";
        int actualizados = db.update("""
            UPDATE usuarios u SET id_rol = destino.id_rol, version_acceso = version_acceso + 1
            FROM roles origen, roles destino
            WHERE u.id_usuario=? AND u.id_rol=origen.id_rol AND origen.nombre=?
              AND destino.nombre=? AND destino.activo
              AND (NOT ? OR (u.estado='ACTIVO' AND u.correo_verificado))
            """, id, anterior, nuevo, cambio.administrador());
        if (actualizados != 1) throw new ResponseStatusException(HttpStatus.CONFLICT);
        revocarSesiones(id);
        db.update("INSERT INTO auditoria_administrativa(id_administrador,id_usuario,estado_anterior,estado_nuevo) VALUES (?,?,?,?)",
                principalId, id, anterior, nuevo);
        return ResponseEntity.noContent().build();
    }

    private void revocarSesiones(long id) {
        db.update("UPDATE sesiones_usuario SET fecha_revocacion=now() WHERE id_usuario=? AND fecha_revocacion IS NULL", id);
    }
}
