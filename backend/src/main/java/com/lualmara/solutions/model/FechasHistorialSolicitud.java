package com.lualmara.solutions.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

import java.time.Instant;

@Entity
@Immutable
@Table(name = "fechas_historial_solicitud")
public class FechasHistorialSolicitud {

    @Id
    @Column(name = "solicitud_id")
    private Long solicitudId;

    @Column(name = "primera_resolucion")
    private Instant primeraResolucion;

    private Instant cierre;

    protected FechasHistorialSolicitud() {
    }
}
