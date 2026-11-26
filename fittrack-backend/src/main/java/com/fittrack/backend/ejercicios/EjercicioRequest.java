package com.fittrack.backend.ejercicios;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public record EjercicioRequest(
        @NotBlank @Size(max = 150) String nombre,
        @Size(max = 4000) String descripcion,
        @Size(max = 8000) String instrucciones,
        @NotNull Dificultad dificultad,
        @NotEmpty @Size(max = 30) List<@NotNull @Positive Long> principales,
        @NotNull @Size(max = 30) List<@NotNull @Positive Long> secundarios,
        @NotEmpty @Size(max = 20) List<@NotNull @Positive Long> equipamientos,
        @NotNull @Size(max = 8) List<@NotNull @Valid Multimedia> multimedia, IconoEjercicio icono,
        String otroEquipamiento) {
    public enum Dificultad { PRINCIPIANTE, INTERMEDIO, AVANZADO }
    public enum Tipo { IMAGEN, GIF, VIDEO }
    public record Multimedia(@NotNull Tipo tipo, @NotBlank @Size(max = 500) String recursoUrl,
            @Size(max = 250) String descripcion) {}
}
