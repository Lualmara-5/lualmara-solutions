package com.lualmara.solutions.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record DecisionResolucionRequest(
        @NotBlank(message = "Indica si la solicitud se cierra o se reabre.")
        @Pattern(regexp = "CERRADA|REABIERTA", message = "La decisión debe ser CERRADA o REABIERTA.")
        String estado,
        @NotNull(message = "La revisión de la solución es obligatoria.")
        @PositiveOrZero(message = "La revisión de la solución debe ser mayor o igual a cero.") Integer revisionResolucion,
        @Size(max = 4000, message = "El motivo admite hasta 4000 caracteres.") String motivo
) {
}
