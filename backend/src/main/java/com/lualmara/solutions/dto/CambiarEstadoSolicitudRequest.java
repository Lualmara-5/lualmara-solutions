package com.lualmara.solutions.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CambiarEstadoSolicitudRequest(
        @NotBlank(message = "El estado es obligatorio.") String estado,
        @Size(max = 4000, message = "La solución admite hasta 4000 caracteres.") String solucion
) {
}
