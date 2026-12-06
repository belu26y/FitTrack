package com.fittrack.backend.entrenamiento;

import com.fittrack.backend.CantidadJson;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.math.BigDecimal;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

public final class EntrenamientoDto {
    private EntrenamientoDto() {}
    public enum Dia { LUNES, MARTES, MIERCOLES, JUEVES, VIERNES, SABADO, DOMINGO }
    public enum Unidad { KG, LB }
    public record Ejercicio(@Positive long idEjercicio, @JsonDeserialize(using=CantidadJson.Entera.class) @Min(1) @Max(50) int series,
            @JsonDeserialize(using=CantidadJson.Entera.class) @Min(1) @Max(50) Integer repsMin, @JsonDeserialize(using=CantidadJson.Entera.class) @Min(1) @Max(50) Integer repsMax,
            @JsonDeserialize(using=CantidadJson.Entera.class) @Min(0) @Max(3600) int descanso, @NotNull Unidad unidad, @Size(max=1000) String notas) {}
    public record Rutina(@NotBlank @Size(max=150) String nombre, @Size(max=300) String descripcion,
            @NotEmpty @Size(max=30) List<@NotNull @Positive Long> grupos,
            @NotEmpty @Size(max=40) List<@NotNull @Valid Ejercicio> ejercicios) {}
    public record DiaPlan(@NotNull Dia dia, @Positive Long idRutina, boolean descanso) {}
    public record Plan(@NotBlank @Size(max=150) String nombre,
            @NotNull @Size(min=7,max=7) List<@NotNull @Valid DiaPlan> dias) {}
    public static final class Serie {
        @NotNull @JsonDeserialize(using=CantidadJson.Entera.class) @Min(1) @Max(50) public Integer repeticiones;
        @NotNull @JsonDeserialize(using=CantidadJson.Decimal.class) @DecimalMin("0") @DecimalMax("999999.99") @Digits(integer=6,fraction=2) public BigDecimal carga;
        public Unidad unidad;
        @JsonDeserialize(using=CantidadJson.Entera.class) @Min(1) @Max(86400) public Integer duracion;
        @Size(max=300) public String notas;
        @Size(max=63) public List<@NotNull @Valid Segmento> segmentos;
        @Valid private ConfiguracionCarga contextoCarga;
        private boolean contextoEnviado;
        @Min(0) @Max(10) private Integer rir;
        private boolean rirEnviado;
        @com.fasterxml.jackson.annotation.JsonSetter("rir")
        public void setRir(tools.jackson.databind.JsonNode valor) {
            rirEnviado=true;
            if(valor==null || valor.isNull()) { rir=null;return; }
            if(!valor.isIntegralNumber() || !valor.canConvertToInt())
                throw new IllegalArgumentException("RIR debe ser un entero entre 0 y 10 o null.");
            rir=valor.intValue();
        }
        Integer rir() { return rir; }
        boolean rirEnviado() { return rirEnviado; }


        @com.fasterxml.jackson.annotation.JsonSetter("contextoCarga")
        public void setContextoCarga(ConfiguracionCarga valor) {
            contextoEnviado = true;
            contextoCarga = valor;
        }

        Integer repeticiones() { return repeticiones; }
        BigDecimal carga() { return carga; }
        Unidad unidad() { return unidad; }
        Integer duracion() { return duracion; }
        String notas() { return notas; }
        List<Segmento> segmentos() { return segmentos; }
        ConfiguracionCarga contextoCarga() { return contextoCarga; }
        boolean contextoEnviado() { return contextoEnviado; }
    }
    public enum ConvencionCarga { TOTAL, POR_MANCUERNA, POR_LADO, CORPORAL }
    public record ConfiguracionCarga(@NotBlank @Size(max=40) String equipo,
            @Size(max=80) String identificacion, @NotBlank @Size(max=120) String configuracion,
            @NotNull ConvencionCarga convencion,
            @JsonDeserialize(using=CantidadJson.Decimal.class) @DecimalMin("0") @Digits(integer=6,fraction=2) BigDecimal asistenciaKg,
            @JsonDeserialize(using=CantidadJson.Decimal.class) @DecimalMin(value="0",inclusive=false) @DecimalMax("500") @Digits(integer=3,fraction=2) BigDecimal pesoCorporalKg) {}
    public record Segmento(@JsonDeserialize(using=CantidadJson.Entera.class) @Min(1) @Max(50) Integer repeticiones,
            @JsonDeserialize(using=CantidadJson.Decimal.class) @DecimalMin("0") @DecimalMax("999999.99") @Digits(integer=6,fraction=2) BigDecimal carga,
            Unidad unidad, @JsonDeserialize(using=CantidadJson.Entera.class) @Min(1) @Max(86400) Integer duracion, @Size(max=300) String notas) {}
    public record Sustitucion(@Positive long idEjercicio) {}
    public record Cierre(@NotNull Estado estado) {}
    public enum Estado { COMPLETADO, CANCELADO, PENDIENTE_COMPLETAR }
}
