package com.fittrack.backend.usuarios;

import java.time.*;
import java.util.Locale;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class GoogleLoginService {
    private final GoogleIdentityService google;
    private final IdentidadFederadaRepository identidades;
    private final UsuarioRepository usuarios;
    private final RolRepository roles;
    private final LoginService login;

    public GoogleLoginService(GoogleIdentityService google, IdentidadFederadaRepository identidades,
            UsuarioRepository usuarios, RolRepository roles, LoginService login) {
        this.google = google; this.identidades = identidades; this.usuarios = usuarios;
        this.roles = roles; this.login = login;
    }

    record ResultadoLogin(LoginResponse sesion, boolean cuentaNueva) {}

    @Transactional
    public ResultadoLogin login(GoogleLoginRequest solicitud) {
        var claims = validar(solicitud.idToken());
        String email = claims.email();
        var ahora = OffsetDateTime.now(ZoneOffset.UTC);
        var identidad = identidades.findByProveedorAndSubjectProveedor(ProveedorIdentidad.GOOGLE, claims.subject()).orElse(null);
        boolean cuentaNueva = identidad == null;
        Usuario usuario;
        if (cuentaNueva) {
            if (usuarios.existsByCorreoIgnoreCase(email)) throw vinculacionRequerida();
            var rol = roles.findByNombre("USUARIO").filter(Rol::isActivo).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.FORBIDDEN, "Cuenta no disponible."));
            usuario = new Usuario();
            usuario.setCorreo(email);
            usuario.setRol(rol);
            usuario.setEstado(EstadoUsuario.ACTIVO);
            usuario.setCorreoVerificado(email.endsWith("@gmail.com")
                    || (claims.hostedDomain() != null && !claims.hostedDomain().isBlank()));
            usuario = usuarios.saveAndFlush(usuario);
            identidad = new IdentidadFederada(usuario, claims, ahora);
            identidades.saveAndFlush(identidad);
        } else {
            usuario = usuarios.findByIdForUpdate(identidad.getUsuario().getIdUsuario())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Cuenta no disponible."));
            if (usuario.getEstado() != EstadoUsuario.ACTIVO || usuario.getRol() == null || !usuario.getRol().isActivo())
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cuenta no disponible.");
            identidad.registrarLogin(claims, ahora);
            identidades.saveAndFlush(identidad);
        }
        return new ResultadoLogin(login.crearSesion(usuario, solicitud.dispositivo(), ahora), cuentaNueva);
    }

    static ResponseStatusException vinculacionRequerida() {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "Inicia sesión con tu contraseña y vincula Google desde Perfil.");
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public void vincular(LoginResponse.UsuarioResumen cuenta, String contrasena, String idToken) {
        GoogleIdentityClaims claims;
        try {
            claims = validar(idToken);
        } catch (ResponseStatusException error) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se pudo verificar la identidad de Google.");
        }
        // La misma fila se bloquea durante cambios de contraseña y vinculaciones de esta cuenta.
        var usuario = usuarios.findByCorreo(cuenta.correo())
                .filter(u -> cuenta.idUsuario().equals(u.getIdUsuario()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Cuenta no disponible."));
        var ahora = OffsetDateTime.now(ZoneOffset.UTC);
        try {
            login.confirmarContrasena(usuario, contrasena, ahora);
        } catch (ResponseStatusException error) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No se pudo confirmar la contraseña.");
        }
        var proveedor = ProveedorIdentidad.GOOGLE;
        var identidad = identidades.findByProveedorAndSubjectProveedor(proveedor, claims.subject()).orElse(null);
        if (identidad != null && usuario.getIdUsuario().equals(identidad.getUsuario().getIdUsuario())) return;
        if (identidad != null || identidades.existsByUsuario_IdUsuarioAndProveedor(usuario.getIdUsuario(), proveedor))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "La cuenta ya tiene una vinculación incompatible.");
        identidades.saveAndFlush(new IdentidadFederada(usuario, claims, ahora));
    }

    private GoogleIdentityClaims validar(String idToken) {
        var claims = google.verificar(idToken);
        if (claims == null || !claims.emailVerified() || claims.subject() == null || claims.subject().isBlank()
                || claims.subject().length() > 255 || claims.email() == null) throw GoogleIdTokenService.invalido();
        String email = claims.email().trim().toLowerCase(Locale.ROOT);
        if (email.length() > 150 || !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) throw GoogleIdTokenService.invalido();
        return new GoogleIdentityClaims(claims.subject(), email, true, claims.hostedDomain());
    }
}
