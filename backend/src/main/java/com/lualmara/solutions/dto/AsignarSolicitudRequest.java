package com.lualmara.solutions.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import static com.lualmara.solutions.model.CategoriaSolicitud.LONGITUD_MAXIMA_CODIGO;

public record AsignarSolicitudRequest(
        @NotBlank(message = "Selecciona una categoría.")
        @Size(max = LONGITUD_MAXIMA_CODIGO, message = "El código de categoría es demasiado largo.")
        String categoria,

        @NotNull(message = "Selecciona un responsable.")
        @Positive(message = "El responsable indicado no es válido.")
        Long responsableId,

        @Positive(message = "La petición de reasignación indicada no es válida.")
        Long reasignacionId,

        @Valid CambiarPrioridadSolicitudRequest cambioPrioridad
) {
}
