CREATE INDEX idx_solicitudes_fecha_creacion_id
    ON solicitudes (fecha_creacion DESC, id DESC);
