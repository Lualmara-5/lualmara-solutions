package com.lualmara.solutions.dto;

import com.lualmara.solutions.model.EstadoSolicitud;
import com.lualmara.solutions.model.PrioridadSolicitud;

import java.util.List;

public record ResultadoBusquedaSolicitud(
        Long id, String titulo, String categoria, EstadoSolicitud estado, PrioridadSolicitud prioridad
) {
    public record Pagina(List<ResultadoBusquedaSolicitud> contenido, int pagina, int tamano,
                         long totalElementos, int totalPaginas) {
    }
}
