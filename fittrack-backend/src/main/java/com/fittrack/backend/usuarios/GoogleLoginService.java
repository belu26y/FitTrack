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

    @Transactional
    public LoginResponse login(GoogleLoginRequest solicitud) {
        var claims = google.verificar(solicitud.idToken());
        if (claims == null || !claims.emailVerified() || claims.subject() == null || claims.subject().isBlank()
                || claims.subject().length() > 255 || claims.email() == null) throw GoogleIdTokenService.invalido();
        String email = claims.email().trim().toLowerCase(Locale.ROOT);
        if (email.length() > 150 || !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) throw GoogleIdTokenService.invalido();
        claims = new GoogleIdentityClaims(claims.subject(), email, true, claims.hostedDomain());
        var ahora = OffsetDateTime.now(ZoneOffset.UTC);
        var identidad = identidades.findByProveedorAndSubjectProveedor(ProveedorIdentidad.GOOGLE, claims.subject()).orElse(null);
        Usuario usuario;
        if (identidad == null) {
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
            usuario = identidad.getUsuario();
            if (usuario.getEstado() != EstadoUsuario.ACTIVO || usuario.getRol() == null || !usuario.getRol().isActivo())
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cuenta no disponible.");
            identidad.registrarLogin(claims, ahora);
            identidades.saveAndFlush(identidad);
        }
        return login.crearSesion(usuario, solicitud.dispositivo(), ahora);
    }

    static ResponseStatusException vinculacionRequerida() {
        return new ResponseStatusException(HttpStatus.CONFLICT,
                "Ya existe una cuenta FitTrack con este correo. Inicia sesión con tu método actual; no se vinculó Google.");
    }
}
