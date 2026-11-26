package com.fittrack.backend.usuarios;

import java.time.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LoginService {
    private final UsuarioRepository usuarios;
    private final SesionUsuarioRepository sesiones;
    private final PasswordEncoder encoder;
    private final TokenService tokens;
    private final Duration refreshDuration;
    private final String dummyHash;
    private final int limite;
    private final Duration bloqueo;

    public LoginService(UsuarioRepository usuarios, SesionUsuarioRepository sesiones,
                        PasswordEncoder encoder, TokenService tokens,
                        @Value("${fittrack.auth.refresh-token-duration}") Duration refreshDuration,
                        @Value("${fittrack.auth.login-max-failures:10}") int limite,
                        @Value("${fittrack.auth.login-lock-duration:15m}") Duration bloqueo) {
        if (refreshDuration.isNegative() || refreshDuration.isZero()) {
            throw new IllegalArgumentException("La duracion del refresh token debe ser positiva.");
        }
        if (limite < 1 || limite > 100 || bloqueo.isNegative() || bloqueo.isZero())
            throw new IllegalArgumentException("Política de bloqueo inválida.");
        this.limite = limite;
        this.bloqueo = bloqueo;
        this.usuarios = usuarios;
        this.sesiones = sesiones;
        this.encoder = encoder;
        this.tokens = tokens;
        this.refreshDuration = refreshDuration;
        // Mantiene el coste del hash también cuando el correo no existe.
        this.dummyHash = encoder.encode(java.util.UUID.randomUUID().toString());
    }

    @Transactional(noRollbackFor = ResponseStatusException.class)
    public LoginResponse login(LoginRequest solicitud) {
        return login(solicitud, true);
    }

    LoginResponse login(LoginRequest solicitud, boolean limitePorCuenta) {
        Usuario usuario = usuarios.findByCorreo(solicitud.correo()).orElse(null);
        OffsetDateTime ahora = OffsetDateTime.now(ZoneOffset.UTC);
        confirmarContrasena(usuario, solicitud.contrasena(), ahora, limitePorCuenta);
        return crearSesion(usuario, solicitud.dispositivo(), ahora);
    }

    void confirmarContrasena(Usuario usuario, String contrasena, OffsetDateTime ahora) {
        confirmarContrasena(usuario, contrasena, ahora, true);
    }

    private void confirmarContrasena(Usuario usuario, String contrasena, OffsetDateTime ahora, boolean limitePorCuenta) {
        if (limitePorCuenta && usuario != null && usuario.getBloqueadoHasta() != null) {
            if (usuario.getBloqueadoHasta().isAfter(ahora)) {
                encoder.matches("intento bloqueado", dummyHash);
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciales inválidas.");
            }
            usuario.reiniciarIntentos();
        }
        String password = PasswordConfig.normalizar(contrasena);
        boolean longitudValida = password != null && password.codePointCount(0, password.length()) <= 128;
        boolean sinPassword = usuario == null || usuario.getContrasenaHash() == null;
        boolean coincide = encoder.matches(longitudValida ? password : "", sinPassword ? dummyHash : usuario.getContrasenaHash());
        if (sinPassword || !coincide || !longitudValida) {
            if (limitePorCuenta && usuario != null) usuario.falloLogin(ahora, limite, bloqueo);
            org.slf4j.LoggerFactory.getLogger(LoginService.class).info("Intento de login rechazado.");
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Credenciales inválidas.");
        }
        if (usuario.getEstado() != EstadoUsuario.ACTIVO || usuario.getRol() == null
                || !usuario.getRol().isActivo()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Cuenta no disponible.");
        }
        if (!usuario.isCorreoVerificado()) throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Debes verificar tu correo electrónico antes de iniciar sesión.");
        usuario.reiniciarIntentos();
        if (encoder.upgradeEncoding(usuario.getContrasenaHash())) usuario.setContrasenaHash(encoder.encode(password));
    }

    // El llamador mantiene la transacción de autenticación, identidad y sesión.
    LoginResponse crearSesion(Usuario usuario, String dispositivo, OffsetDateTime ahora) {
        String refresh = tokens.refreshToken();
        var sesion = sesiones.saveAndFlush(new SesionUsuario(usuario, tokens.hashRefresh(refresh),
                dispositivo, ahora, ahora.plus(refreshDuration)));
        String access = tokens.accessToken(usuario, sesion.getIdSesion(), ahora.toInstant());
        return new LoginResponse(access, refresh, "Bearer", TokenService.ACCESS_SECONDS,
                new LoginResponse.UsuarioResumen(usuario.getIdUsuario(), usuario.getCorreo(), usuario.getRol().getNombre()));
    }
}
