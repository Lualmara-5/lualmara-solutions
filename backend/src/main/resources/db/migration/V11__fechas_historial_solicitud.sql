CREATE VIEW fechas_historial_solicitud AS
SELECT s.id AS solicitud_id,
       CASE WHEN hitos.primera_resolucion >= s.fecha_creacion THEN hitos.primera_resolucion END AS primera_resolucion,
       hitos.cierre
FROM solicitudes s
JOIN (
    SELECT solicitud_id,
           min(fecha) FILTER (WHERE estado_nuevo = 'RESUELTA') AS primera_resolucion,
           min(fecha) FILTER (WHERE estado_nuevo = 'CERRADA') AS cierre
    FROM cambios_estado_solicitud
    WHERE estado_nuevo IN ('RESUELTA', 'CERRADA')
    GROUP BY solicitud_id
) hitos ON hitos.solicitud_id = s.id;
