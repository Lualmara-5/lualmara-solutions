CREATE TABLE reducciones_capacidad (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    solicitud_id bigint NOT NULL REFERENCES solicitudes(id),
    responsable_id bigint NOT NULL REFERENCES cuentas(id),
    limite smallint NOT NULL CHECK (limite BETWEEN 1 AND 2),
    motivo varchar(4000) NOT NULL CHECK (btrim(motivo) <> ''),
    solicitada_en timestamptz NOT NULL DEFAULT clock_timestamp(),
    aprobada boolean,
    decidida_por bigint REFERENCES cuentas(id),
    decidida_en timestamptz,
    finalizada_por bigint REFERENCES cuentas(id),
    finalizada_en timestamptz,
    CHECK ((aprobada IS NULL) = (decidida_por IS NULL) AND (aprobada IS NULL) = (decidida_en IS NULL)),
    CHECK ((finalizada_por IS NULL) = (finalizada_en IS NULL))
);

CREATE UNIQUE INDEX reduccion_activa_por_responsable
    ON reducciones_capacidad (responsable_id) WHERE finalizada_en IS NULL;
CREATE INDEX reducciones_por_solicitud ON reducciones_capacidad (solicitud_id);

CREATE VIEW cargas_responsables AS
SELECT c.id AS cuenta_id, c.disponible,
       COALESCE(casos.total, 0) AS activas,
       COALESCE(r.limite, 3) AS limite
FROM cuentas c
LEFT JOIN (
    SELECT responsable_id, count(*) AS total FROM solicitudes
    WHERE estado IN ('ASIGNADA', 'EN_PROCESO', 'REABIERTA') AND responsable_id IS NOT NULL
    GROUP BY responsable_id
) casos ON casos.responsable_id = c.id
LEFT JOIN reducciones_capacidad r ON r.responsable_id = c.id
    AND r.aprobada IS TRUE AND r.finalizada_en IS NULL;
