package com.lualmara.solutions.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import static com.lualmara.solutions.model.CategoriaSolicitud.LONGITUD_MAXIMA_CODIGO;
import static com.lualmara.solutions.model.Solicitud.LONGITUD_MAXIMA_DESCRIPCION;
import static com.lualmara.solutions.model.Solicitud.LONGITUD_MAXIMA_TITULO;

public record CrearSolicitudRequest(
        @NotBlank(message = "El título debe contener texto.")
        @Size(max = LONGITUD_MAXIMA_TITULO, message = "El título admite hasta {max} caracteres.")
        String titulo,

        @NotBlank(message = "La descripción debe contener texto.")
        @Size(max = LONGITUD_MAXIMA_DESCRIPCION, message = "La descripción admite hasta {max} caracteres.")
        String descripcion,

        @NotBlank(message = "Selecciona una categoría.")
        @Size(max = LONGITUD_MAXIMA_CODIGO, message = "El código de categoría es demasiado largo.")
        String categoria
) {
}
