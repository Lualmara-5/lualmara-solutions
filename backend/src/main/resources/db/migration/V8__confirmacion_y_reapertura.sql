ALTER TABLE solicitudes
    ADD COLUMN revision_resolucion integer NOT NULL DEFAULT 0;

ALTER TABLE cambios_estado_solicitud
    ADD COLUMN motivo varchar(4000),
    DROP CONSTRAINT cambios_estado_transicion_valida,
    ADD CONSTRAINT cambios_estado_transicion_valida CHECK (
        (estado_anterior IN ('ASIGNADA', 'REABIERTA') AND estado_nuevo = 'EN_PROCESO'
            AND solucion IS NULL AND motivo IS NULL)
        OR (estado_anterior = 'EN_PROCESO' AND estado_nuevo = 'RESUELTA'
            AND solucion IS NOT NULL AND btrim(solucion) <> '' AND motivo IS NULL)
        OR (estado_anterior = 'RESUELTA' AND estado_nuevo = 'CERRADA'
            AND solucion IS NULL AND motivo IS NULL)
        OR (estado_anterior = 'RESUELTA' AND estado_nuevo = 'REABIERTA'
            AND solucion IS NULL AND motivo IS NOT NULL AND btrim(motivo) <> '')
    );
