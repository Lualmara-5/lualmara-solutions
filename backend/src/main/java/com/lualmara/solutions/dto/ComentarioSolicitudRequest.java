package com.lualmara.solutions.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ComentarioSolicitudRequest(
        @NotBlank(message = "Escribe un comentario.")
        @Size(max = 4000, message = "El comentario admite hasta 4000 caracteres.")
        String mensaje
) {
}
