package com.fittrack.backend.usuarios;

import java.time.OffsetDateTime;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccessService {
    private final TokenService tokens;
    private final UsuarioRepository usuarios;

    public AccessService(TokenService tokens, UsuarioRepository usuarios) {
        this.tokens = tokens;
        this.usuarios = usuarios;
    }

    @Transactional(readOnly = true)
    public LoginResponse.UsuarioResumen autenticar(String token) {
        var jwt = tokens.validarAccess(token);
        var usuario = usuarios.findById(Long.valueOf(jwt.getSubject()))
                .orElseThrow(() -> new BadCredentialsException("Access inválido."));
        var rol = usuario.getRol();
        if (usuario.getEstado() != EstadoUsuario.ACTIVO || !usuario.isCorreoVerificado()
                || rol == null || !rol.isActivo() || rol.getNombre() == null || rol.getNombre().isBlank()
                || !usuario.getCorreo().equals(jwt.getClaimAsString("correo"))
                || !rol.getNombre().equals(jwt.getClaimAsString("rol"))
                || (usuario.getBloqueadoHasta() != null && usuario.getBloqueadoHasta().isAfter(OffsetDateTime.now()))) {
            throw new BadCredentialsException("Access inválido.");
        }
        return new LoginResponse.UsuarioResumen(usuario.getIdUsuario(), usuario.getCorreo(), rol.getNombre());
    }
}
