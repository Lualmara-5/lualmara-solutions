CREATE TABLE comentarios_solicitud (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    solicitud_id bigint NOT NULL REFERENCES solicitudes(id),
    autor_id bigint NOT NULL REFERENCES cuentas(id),
    fecha timestamptz NOT NULL DEFAULT clock_timestamp(),
    mensaje varchar(4000) NOT NULL CHECK (btrim(mensaje) <> '')
);

CREATE INDEX comentarios_por_solicitud ON comentarios_solicitud (solicitud_id, fecha, id);

CREATE TABLE cambios_estado_solicitud (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    solicitud_id bigint NOT NULL REFERENCES solicitudes(id),
    autor_id bigint NOT NULL REFERENCES cuentas(id),
    fecha timestamptz NOT NULL DEFAULT clock_timestamp(),
    estado_anterior varchar(20) NOT NULL,
    estado_nuevo varchar(20) NOT NULL,
    solucion varchar(4000),
    CONSTRAINT cambios_estado_transicion_valida CHECK (
        (estado_anterior = 'ASIGNADA' AND estado_nuevo = 'EN_PROCESO' AND solucion IS NULL)
        OR (estado_anterior = 'EN_PROCESO' AND estado_nuevo = 'RESUELTA'
            AND solucion IS NOT NULL AND btrim(solucion) <> '')
    )
);

CREATE INDEX cambios_estado_por_solicitud ON cambios_estado_solicitud (solicitud_id, fecha, id);
