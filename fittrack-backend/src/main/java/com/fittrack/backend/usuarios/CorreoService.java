package com.fittrack.backend.usuarios;

import java.time.OffsetDateTime;

public interface CorreoService {
    void enviarVerificacionCorreo(String correo, String token, OffsetDateTime expiracion);
    void enviarRecuperacionContrasena(String correo, String token, OffsetDateTime expiracion);
    void enviarContrasenaModificada(String correo);
    void enviarCambioCorreo(String correo, String codigo);
}
