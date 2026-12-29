package com.lualmara.solutions.dto;

import com.lualmara.solutions.model.PrioridadSolicitud;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import static com.lualmara.solutions.model.Solicitud.LONGITUD_MAXIMA_DESCRIPCION;

public record CambiarPrioridadSolicitudRequest(
        @NotBlank(message = "Selecciona una prioridad.")
        @Pattern(regexp = "BAJA|NORMAL|ALTA|CRITICA", message = "La prioridad indicada no es válida.")
        String prioridad,
        @NotBlank(message = "Escribe el motivo del cambio de prioridad.")
        @Size(max = LONGITUD_MAXIMA_DESCRIPCION, message = "El motivo admite hasta 4000 caracteres.")
        String motivo
) {
    public PrioridadSolicitud nivel() {
        return PrioridadSolicitud.valueOf(prioridad);
    }
}
