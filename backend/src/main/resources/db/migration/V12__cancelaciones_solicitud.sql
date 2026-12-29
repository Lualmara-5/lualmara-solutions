CREATE TABLE cancelaciones_solicitud (
    solicitud_id bigint PRIMARY KEY REFERENCES solicitudes(id),
    autor_id bigint NOT NULL REFERENCES cuentas(id),
    fecha timestamptz NOT NULL DEFAULT clock_timestamp(),
    estado_anterior varchar(20) NOT NULL CHECK (estado_anterior IN ('PENDIENTE', 'ASIGNADA', 'EN_PROCESO', 'REABIERTA')),
    motivo varchar(24) NOT NULL CHECK (motivo IN ('DUPLICADA', 'RETIRO_SOLICITADO', 'REGISTRO_ERRONEO', 'FUERA_DE_ALCANCE')),
    justificacion varchar(4000) NOT NULL CHECK (btrim(justificacion) <> ''),
    solicitud_original_id bigint REFERENCES solicitudes(id),
    CHECK ((motivo = 'DUPLICADA') = (solicitud_original_id IS NOT NULL)),
    CHECK (solicitud_original_id <> solicitud_id)
);

CREATE INDEX cancelaciones_por_original ON cancelaciones_solicitud (solicitud_original_id)
    WHERE solicitud_original_id IS NOT NULL;
