package com.fittrack.backend.usuarios;

import java.time.OffsetDateTime;
import java.util.Locale;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mail.MailException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import com.fittrack.backend.perfiles.PerfilService;

@RestController
@RequestMapping("/api/v1/admin/perfil")
public class AdminPerfilController {
    private final UsuarioRepository usuarios;
    private final PerfilService perfiles;
    private final LoginService login;
    private final TokenService tokens;
    private final CorreoService correo;
    private final LimitesAcceso limites;
    private final TokenRecuperacionContrasenaRepository recuperacion;

    public AdminPerfilController(UsuarioRepository usuarios, PerfilService perfiles, LoginService login,
            TokenService tokens, CorreoService correo, LimitesAcceso limites,
            TokenRecuperacionContrasenaRepository recuperacion) {
        this.usuarios = usuarios;
        this.perfiles = perfiles;
        this.login = login;
        this.tokens = tokens;
        this.correo = correo;
        this.limites = limites;
        this.recuperacion = recuperacion;
    }

    record PerfilAdmin(String nombre, String apellidos, String correo, boolean correoPendiente) {}
    record Datos(@NotBlank @Size(max = 100) String nombre, @Size(max = 100) String apellidos,
                 @NotBlank @Email @Size(max = 150) String correo, @Size(max = 256) String contrasena) {
        Datos {
            if (correo != null) correo = correo.strip().toLowerCase(Locale.ROOT);
            if (nombre != null) nombre = nombre.strip();
            if (apellidos != null) apellidos = apellidos.strip();
        }
        @Override public String toString() { return "Datos[contenido protegido]"; }
    }
    record Confirmacion(@NotBlank @Size(max = 2048) String codigo) {
        @Override public String toString() { return "Confirmacion[contenido protegido]"; }
    }

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<PerfilAdmin> consultar(@AuthenticationPrincipal LoginResponse.UsuarioResumen actor) {
        var usuario = usuarios.findById(actor.idUsuario())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
        return respuesta(actor, usuario, false);
    }

    @PutMapping
    @Transactional(noRollbackFor = ResponseStatusException.class)
    public ResponseEntity<PerfilAdmin> guardar(@AuthenticationPrincipal LoginResponse.UsuarioResumen actor,
            @Valid @RequestBody Datos datos) {
        var usuario = bloquear(actor);
        boolean cambioCorreo = !usuario.getCorreo().equals(datos.correo());
        if (cambioCorreo) {
            if (datos.contrasena() == null || datos.contrasena().isBlank())
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Confirma tu contraseña actual.");
            var ahora = OffsetDateTime.now();
            try { login.confirmarContrasena(usuario, datos.contrasena(), ahora); }
            catch (ResponseStatusException ex) { throw new ResponseStatusException(HttpStatus.FORBIDDEN); }
            exigirDisponible(datos.correo());
            limites.limitarCambioCorreo(usuario.getIdUsuario());
            try { correo.enviarCambioCorreo(datos.correo(), tokens.tokenCambioCorreo(usuario, datos.correo(), ahora.toInstant())); }
            catch (MailException ex) { throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE); }
        }
        perfiles.actualizarNombre(actor, datos.nombre(), datos.apellidos());
        return respuesta(actor, usuario, cambioCorreo);
    }

    @PostMapping("/confirmar-correo")
    @Transactional
    public ResponseEntity<PerfilAdmin> confirmar(@AuthenticationPrincipal LoginResponse.UsuarioResumen actor,
            @Valid @RequestBody Confirmacion confirmacion) {
        var usuario = bloquear(actor);
        String nuevo;
        try { nuevo = tokens.correoConfirmado(confirmacion.codigo().strip(), usuario); }
        catch (JwtException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Código inválido o vencido."); }
        exigirDisponible(nuevo);
        var ahora = OffsetDateTime.now();
        recuperacion.findByUsuarioOrderByFechaCreacionDesc(usuario).stream()
                .filter(token -> token.activo(ahora)).forEach(token -> token.invalidar(ahora));
        usuario.cambiarCorreoVerificado(nuevo);
        try { usuarios.flush(); }
        catch (DataIntegrityViolationException ex) { throw new ResponseStatusException(HttpStatus.CONFLICT); }
        return respuesta(actor, usuario, false);
    }

    private Usuario bloquear(LoginResponse.UsuarioResumen actor) {
        return usuarios.findByIdForUpdate(actor.idUsuario())
                .filter(u -> u.getEstado() == EstadoUsuario.ACTIVO && u.isCorreoVerificado()
                    && actor.correo().equals(u.getCorreo()) && u.getRol() != null
                    && u.getRol().isActivo() && "ADMINISTRADOR".equals(u.getRol().getNombre()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN));
    }

    private void exigirDisponible(String email) {
        if (usuarios.existsByCorreoIgnoreCase(email)) throw new ResponseStatusException(HttpStatus.CONFLICT);
    }

    private ResponseEntity<PerfilAdmin> respuesta(LoginResponse.UsuarioResumen actor, Usuario usuario, boolean pendiente) {
        var perfil = perfiles.consultar(actor);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new PerfilAdmin(perfil.nombre(), perfil.apellidos(), usuario.getCorreo(), pendiente));
    }
}
