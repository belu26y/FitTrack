package com.fittrack.backend.usuarios;

import java.util.Locale;
import jakarta.validation.constraints.*;

public record RegistroRequest(@NotBlank @Email @Size(max = 150) String correo,
                              @NotNull String contrasena) {
    public RegistroRequest {
        correo = correo == null ? null : correo.trim().toLowerCase(Locale.ROOT);
        contrasena = PasswordConfig.normalizar(contrasena);
    }
    @Override
    public String toString() { return "RegistroRequest[contenido protegido]"; }
}
