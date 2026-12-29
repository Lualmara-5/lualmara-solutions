package com.lualmara.solutions.dto;

import com.lualmara.solutions.model.MotivoCancelacion;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import static com.lualmara.solutions.model.Solicitud.LONGITUD_MAXIMA_DESCRIPCION;

public record CancelarSolicitudRequest(
        @NotNull(message = "Selecciona un motivo de cancelación.") MotivoCancelacion motivo,
        @NotBlank(message = "Escribe la justificación de la cancelación.")
        @Size(max = LONGITUD_MAXIMA_DESCRIPCION, message = "La justificación admite hasta 4000 caracteres.")
        String justificacion,
        @Positive(message = "El ID de la solicitud original debe ser positivo.") Long solicitudOriginalId
) {
}
