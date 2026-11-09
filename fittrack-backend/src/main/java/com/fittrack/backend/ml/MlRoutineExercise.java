package com.fittrack.backend.ml;

import com.fasterxml.jackson.annotation.JsonProperty;

public record MlRoutineExercise(
        @JsonProperty("id_ejercicio") String idEjercicio,
        String nombre,
        @JsonProperty("patron_movimiento") String patronMovimiento,
        String dificultad,
        String prioridad,
        @JsonProperty("probabilidad_estimada") Double probabilidadEstimada,
        Integer series,
        String repeticiones) {

    boolean completa() {
        return idEjercicio != null && nombre != null && patronMovimiento != null
                && dificultad != null && prioridad != null && probabilidadEstimada != null
                && series != null && repeticiones != null;
    }
}
