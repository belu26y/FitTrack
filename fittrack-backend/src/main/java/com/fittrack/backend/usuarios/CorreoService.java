package com.fittrack.backend.usuarios;

import java.time.OffsetDateTime;

public interface CorreoService {
    void enviarVerificacionCorreo(String correo, String token, OffsetDateTime expiracion);
}
