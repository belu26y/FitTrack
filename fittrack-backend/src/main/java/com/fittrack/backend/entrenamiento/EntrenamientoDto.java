package com.fittrack.backend.entrenamiento;

import java.math.BigDecimal;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public final class EntrenamientoDto {
    private EntrenamientoDto() {}
    public enum Dia { LUNES, MARTES, MIERCOLES, JUEVES, VIERNES, SABADO, DOMINGO }
    public enum Unidad { KG, LB }
    public record Ejercicio(@Positive long idEjercicio, @Min(1) @Max(50) int series,
            @Min(1) @Max(1000) Integer repsMin, @Min(1) @Max(1000) Integer repsMax,
            @Min(0) @Max(3600) int descanso, @NotNull Unidad unidad, @Size(max=1000) String notas) {}
    public record Rutina(@NotBlank @Size(max=150) String nombre, @Size(max=300) String descripcion,
            @NotEmpty @Size(max=30) List<@NotNull @Positive Long> grupos,
            @NotEmpty @Size(max=40) List<@NotNull @Valid Ejercicio> ejercicios) {}
    public record DiaPlan(@NotNull Dia dia, @Positive Long idRutina, boolean descanso) {}
    public record Plan(@NotBlank @Size(max=150) String nombre,
            @NotNull @Size(min=7,max=7) List<@NotNull @Valid DiaPlan> dias) {}
    public record Serie(@Min(1) @Max(1000) Integer repeticiones,
            @DecimalMin("0") @DecimalMax("999999.99") @Digits(integer=6,fraction=2) BigDecimal carga,
            Unidad unidad, @Min(1) @Max(86400) Integer duracion, @Size(max=300) String notas,
            @Size(max=63) List<@NotNull @Valid Segmento> segmentos) {}
    public record Segmento(@Min(1) @Max(1000) Integer repeticiones,
            @DecimalMin("0") @DecimalMax("999999.99") @Digits(integer=6,fraction=2) BigDecimal carga,
            Unidad unidad, @Min(1) @Max(86400) Integer duracion, @Size(max=300) String notas) {}
    public record Sustitucion(@Positive long idEjercicio) {}
    public record Cierre(@NotNull Estado estado) {}
    public enum Estado { COMPLETADO, CANCELADO, PENDIENTE_COMPLETAR }
}
