package com.lualmara.solutions.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PedirReduccionCapacidadRequest(
        @NotNull @Min(1) @Max(2) Integer limite,
        @NotBlank @Size(max = 4000) String motivo
) {
}
