package com.lualmara.solutions.dto;

import jakarta.validation.constraints.Size;

import static com.lualmara.solutions.model.Solicitud.LONGITUD_MAXIMA_DESCRIPCION;

public record RetirarAdjuntoSolicitudRequest(
        @Size(max = LONGITUD_MAXIMA_DESCRIPCION, message = "El motivo admite hasta 4000 caracteres.")
        String motivo
) {
}
