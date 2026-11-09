package com.fittrack.backend.usuarios;

import java.util.Locale;
import jakarta.validation.constraints.*;

public record LoginRequest(@NotBlank @Email @Size(max = 150) String correo,
                           @NotNull @Size(min = 1, max = 256) String contrasena,
                           @Size(max = 150) String dispositivo) {
    public LoginRequest {
        contrasena = PasswordConfig.normalizar(contrasena);
        correo = correo == null ? null : correo.trim().toLowerCase(Locale.ROOT);
        dispositivo = dispositivo == null ? null : dispositivo.trim();
    }

    @com.fasterxml.jackson.annotation.JsonAnySetter
    public void campoDesconocido(String nombre, Object valor) {
        throw new IllegalArgumentException("Campo no admitido en login.");
    }

    @Override
    public String toString() { return "LoginRequest[contenido protegido]"; }
}
