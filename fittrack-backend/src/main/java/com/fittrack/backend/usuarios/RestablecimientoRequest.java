package com.fittrack.backend.usuarios;

import jakarta.validation.constraints.*;

public record RestablecimientoRequest(@NotBlank @Size(max = 43) String token,
                                      @NotNull String nuevaContrasena) {
    public RestablecimientoRequest { nuevaContrasena = PasswordConfig.normalizar(nuevaContrasena); }
    @Override public String toString() { return "RestablecimientoRequest[contenido protegido]"; }
}
