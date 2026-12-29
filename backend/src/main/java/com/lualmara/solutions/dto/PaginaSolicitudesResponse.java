package com.lualmara.solutions.dto;

import java.util.List;

public record PaginaSolicitudesResponse(
        List<SolicitudResponse> contenido,
        int pagina,
        int tamano,
        long totalElementos,
        int totalPaginas
) {
}
