package com.fittrack.backend.perfiles;

import com.fittrack.backend.CantidadJson;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import java.util.List;
import jakarta.validation.constraints.*;

public record PerfilRequest(
        @NotBlank @Size(max = 100) String nombre,
        @Size(max = 100) String apellidos,
        @Pattern(regexp = "[a-z0-9_]{3,30}") String nombreUsuario,
        @NotNull @PastOrPresent LocalDate fechaNacimiento,
        @JsonDeserialize(using=CantidadJson.Decimal.class) @DecimalMin("50") @DecimalMax("300") @Digits(integer = 3, fraction = 2) BigDecimal estaturaCm,
        @JsonDeserialize(using=CantidadJson.Decimal.class) @DecimalMin("1") @DecimalMax("500") @Digits(integer = 3, fraction = 2) BigDecimal pesoKg,
        @Pattern(regexp = "PRINCIPIANTE|INTERMEDIO|AVANZADO") String nivelExperiencia,
        @JsonDeserialize(using=CantidadJson.Entera.class) @Min(1) @Max(7) Integer disponibilidadSemanal,
        List<@NotNull @Positive Long> idsObjetivos,
        @Pattern(regexp = "NO_ESPECIFICADO|MUJER|HOMBRE|NO_BINARIO|OTRO") String genero) {
    public PerfilRequest {
        nombre = limpiar(nombre); apellidos = limpiar(apellidos);
        nombreUsuario = limpiar(nombreUsuario);
        if (nombreUsuario != null) nombreUsuario = nombreUsuario.toLowerCase(Locale.ROOT);
        nivelExperiencia = limpiar(nivelExperiencia); genero = limpiar(genero);
    }
    private static String limpiar(String texto) { return texto == null || texto.isBlank() ? null : texto.trim(); }
    @Override public String toString() { return "PerfilRequest[contenido protegido]"; }
}
