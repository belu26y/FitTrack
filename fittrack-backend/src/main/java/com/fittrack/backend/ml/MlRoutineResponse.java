package com.fittrack.backend.ml;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonProperty;

public record MlRoutineResponse(
        String estado,
        @JsonProperty("cantidad_solicitada") Integer cantidadSolicitada,
        @JsonProperty("cantidad_generada") Integer cantidadGenerada,
        String mensaje,
        List<MlRoutineExercise> rutina, String modelo, String version, String datasetSha256) {

    boolean completa() {
        return estado != null && cantidadSolicitada != null && cantidadGenerada != null
                && mensaje != null && rutina != null
                && rutina.stream().allMatch(ejercicio -> ejercicio != null && ejercicio.completa());
    }
}
