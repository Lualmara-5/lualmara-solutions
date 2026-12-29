ALTER TABLE cuentas ADD COLUMN disponible boolean NOT NULL DEFAULT true;

CREATE TABLE reasignaciones_solicitud (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    solicitud_id bigint NOT NULL REFERENCES solicitudes(id),
    responsable_anterior_id bigint NOT NULL REFERENCES cuentas(id),
    motivo varchar(4000) NOT NULL CHECK (btrim(motivo) <> ''),
    fecha_solicitud timestamptz NOT NULL DEFAULT clock_timestamp(),
    finalizada_por_id bigint REFERENCES cuentas(id),
    responsable_nuevo_id bigint REFERENCES cuentas(id),
    fecha_fin timestamptz,
    CHECK (
        (fecha_fin IS NULL AND finalizada_por_id IS NULL AND responsable_nuevo_id IS NULL)
        OR (fecha_fin IS NOT NULL AND finalizada_por_id IS NOT NULL)
    ),
    CHECK (responsable_anterior_id <> responsable_nuevo_id),
    UNIQUE (solicitud_id, id)
);

CREATE UNIQUE INDEX reasignacion_abierta_por_solicitud
    ON reasignaciones_solicitud (solicitud_id) WHERE fecha_fin IS NULL;

ALTER TABLE solicitudes ADD COLUMN reasignacion_pendiente_id bigint;
ALTER TABLE solicitudes ADD FOREIGN KEY (id, reasignacion_pendiente_id)
    REFERENCES reasignaciones_solicitud (solicitud_id, id);
