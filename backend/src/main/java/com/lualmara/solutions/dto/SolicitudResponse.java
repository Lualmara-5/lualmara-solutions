package com.lualmara.solutions.dto;

import com.lualmara.solutions.model.EstadoSolicitud;
import com.lualmara.solutions.model.PrioridadSolicitud;
import com.lualmara.solutions.identidad.ResponsableResumen;

import java.time.Instant;

public record SolicitudResponse(
        Long id,
        String titulo,
        String descripcion,
        CategoriaResponse categoria,
        ResponsableResumen responsable,
        EstadoSolicitud estado,
        PrioridadSolicitud prioridad,
        Instant fechaCreacion,
        boolean puedeEditar,
        boolean puedeCambiarEstado,
        boolean puedeComentar,
        boolean esSolicitante,
        int revisionResolucion,
        Long reasignacionPendienteId,
        boolean puedePedirReasignacion,
        ReduccionCapacidadResponse reduccionCapacidad
) {
}
