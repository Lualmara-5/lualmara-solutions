package com.lualmara.solutions.dto;

import com.lualmara.solutions.model.EstadoSolicitud;
import com.lualmara.solutions.model.MotivoCancelacion;
import com.lualmara.solutions.model.PrioridadSolicitud;

import java.time.Instant;

public record EventoSolicitudResponse(
        String clave,
        Tipo tipo,
        String autor,
        Instant fecha,
        String mensaje,
        EstadoSolicitud estadoAnterior,
        EstadoSolicitud estadoNuevo,
        String responsable,
        String categoriaAnterior,
        String categoriaAsignada,
        String responsableAnterior,
        MotivoCancelacion motivoCancelacion,
        String solicitudOriginalId,
        PrioridadSolicitud prioridadAnterior,
        PrioridadSolicitud prioridadNueva,
        String adjuntoNombre
) {
    public enum Tipo {
        ASIGNACION, ESTADO, COMENTARIO, PETICION_REASIGNACION, REASIGNACION, REASIGNACION_CANCELADA,
        PETICION_CAPACIDAD, CAPACIDAD_APROBADA, CAPACIDAD_RECHAZADA, CAPACIDAD_FINALIZADA, CANCELACION, CAMBIO_PRIORIDAD,
        ADJUNTO_SUBIDO, ADJUNTO_RETIRADO
    }
}
