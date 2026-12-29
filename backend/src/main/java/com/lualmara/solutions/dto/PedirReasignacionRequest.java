package com.lualmara.solutions.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PedirReasignacionRequest(
        @NotBlank(message = "Escribe el motivo de la reasignación.")
        @Size(max = 4000, message = "El motivo admite hasta 4000 caracteres.")
        String motivo
) {
}
