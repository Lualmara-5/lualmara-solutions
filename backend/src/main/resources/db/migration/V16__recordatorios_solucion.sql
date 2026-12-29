ALTER TABLE notificaciones_solicitud
    ADD COLUMN revision_resolucion integer,
    DROP CONSTRAINT notificaciones_solicitud_tipo_check,
    ADD CONSTRAINT notificaciones_solicitud_tipo_check CHECK (tipo IN (
        'SOLICITUD_CREADA', 'ASIGNADA', 'REASIGNADA', 'REASIGNACION_SOLICITADA',
        'REDUCCION_SOLICITADA', 'REDUCCION_APROBADA', 'REDUCCION_RECHAZADA',
        'COMENTARIO_NUEVO', 'ADJUNTO_NUEVO', 'ACTIVIDAD_NUEVA',
        'PRIORIDAD_ALTA', 'PRIORIDAD_CRITICA',
        'SOLUCION_REGISTRADA', 'RECORDATORIO_SOLUCION_3', 'RECORDATORIO_SOLUCION_7',
        'REABIERTA', 'CERRADA', 'CANCELADA'
    )),
    ADD CONSTRAINT notificaciones_revision_recordatorio CHECK (
        CASE WHEN tipo IN ('RECORDATORIO_SOLUCION_3', 'RECORDATORIO_SOLUCION_7')
             THEN revision_resolucion IS NOT NULL AND revision_resolucion >= 0
             ELSE revision_resolucion IS NULL
        END
    );

CREATE UNIQUE INDEX recordatorios_por_revision
    ON notificaciones_solicitud (solicitud_id, revision_resolucion, tipo)
    WHERE revision_resolucion IS NOT NULL;

CREATE INDEX cambios_estado_ultima_resolucion
    ON cambios_estado_solicitud (solicitud_id, id DESC) WHERE estado_nuevo = 'RESUELTA';
