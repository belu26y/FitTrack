package com.fittrack.backend.usuarios;
import java.util.Locale;
import jakarta.validation.constraints.*;
public record ReenvioRequest(@NotBlank @Email @Size(max = 150) String correo) {
    public ReenvioRequest { correo = correo == null ? null : correo.trim().toLowerCase(Locale.ROOT); }
}
