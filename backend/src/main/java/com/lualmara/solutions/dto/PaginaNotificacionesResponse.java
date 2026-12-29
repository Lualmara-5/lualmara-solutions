package com.lualmara.solutions.dto;

import com.lualmara.solutions.model.TipoNotificacion;

import java.time.Instant;
import java.util.List;

public record PaginaNotificacionesResponse(
        List<Notificacion> contenido, long noLeidas, long totalElementos, int pagina, int tamano
) {
    public record Notificacion(Long id, Long solicitudId, TipoNotificacion tipo,
                               Instant fecha, boolean leida, int cantidad) {
    }
}
