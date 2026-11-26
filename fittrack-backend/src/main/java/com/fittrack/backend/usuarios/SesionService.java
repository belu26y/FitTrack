package com.fittrack.backend.usuarios;

import java.time.*;
import java.util.Base64;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SesionService {
    private final UsuarioRepository usuarios;
    private final SesionUsuarioRepository sesiones;
    private final TokenService tokens;

    public SesionService(UsuarioRepository usuarios, SesionUsuarioRepository sesiones, TokenService tokens) {
        this.usuarios = usuarios;
        this.sesiones = sesiones;
        this.tokens = tokens;
    }

    @Transactional
    public LoginResponse refresh(RefreshTokenRequest solicitud) {
        var sesion = bloquear(hashValidado(solicitud));
        var ahora = OffsetDateTime.now(ZoneOffset.UTC);
        if (sesion == null || !sesion.activa(ahora)) throw invalido();
        var usuario = sesion.getUsuario();
        if (usuario == null || usuario.getEstado() != EstadoUsuario.ACTIVO || !usuario.isCorreoVerificado()
                || usuario.getRol() == null || !usuario.getRol().isActivo()
                || (usuario.getBloqueadoHasta() != null && usuario.getBloqueadoHasta().isAfter(ahora))) throw invalido();
        String access = tokens.accessToken(usuario, sesion.getIdSesion(), ahora.toInstant());
        String refresh = tokens.refreshToken();
        // La rotación conserva la expiración absoluta fijada al iniciar sesión.
        sesion.rotar(tokens.hashRefresh(refresh));
        sesiones.saveAndFlush(sesion);
        return new LoginResponse(access, refresh, "Bearer", TokenService.ACCESS_SECONDS,
                new LoginResponse.UsuarioResumen(usuario.getIdUsuario(), usuario.getCorreo(), usuario.getRol().getNombre()));
    }

    @Transactional
    public void logout(RefreshTokenRequest solicitud) {
        var sesion = bloquear(hashValidado(solicitud));
        if (sesion != null) {
            sesion.revocar(OffsetDateTime.now(ZoneOffset.UTC));
            sesiones.saveAndFlush(sesion);
        }
    }

    private SesionUsuario bloquear(String hash) {
        var correo = sesiones.findCorreoByHash(hash).orElse(null);
        if (correo == null) return null;
        // Usuario antes de sesión, igual que recuperación; releer el hash después del lock.
        if (usuarios.findByCorreo(correo).isEmpty()) return null;
        return sesiones.findByHashForUpdate(hash).orElse(null);
    }

    private String hashValidado(RefreshTokenRequest solicitud) {
        String token = solicitud == null ? null : solicitud.refreshToken();
        if (token == null || !token.matches("[A-Za-z0-9_-]{43}")) throw invalido();
        if (!Base64.getUrlEncoder().withoutPadding().encodeToString(Base64.getUrlDecoder().decode(token)).equals(token))
            throw invalido();
        return tokens.hashRefresh(token);
    }

    private static ResponseStatusException invalido() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Refresh token inválido o expirado.");
    }
}
