package com.fittrack.backend.ml;

import java.util.List;
import jakarta.validation.constraints.NotNull;

public record MlRoutineRequest(
        @NotNull String objetivo,
        @NotNull String nivel,
        @NotNull String musculo,
        @NotNull Integer tiempo,
        @NotNull List<@NotNull String> equipamiento) {}
