package com.lualmara.solutions.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record DecidirReduccionCapacidadRequest(
        @NotNull @Positive Long reduccionId,
        @NotNull Boolean aprobada
) {
}
