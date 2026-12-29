package com.lualmara.solutions.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "categorias_solicitud")
public class CategoriaSolicitud {

    public static final int LONGITUD_MAXIMA_CODIGO = 40;

    @Id
    @Column(length = LONGITUD_MAXIMA_CODIGO)
    private String codigo;

    @Column(length = 100, nullable = false)
    private String nombre;

    @Column(nullable = false)
    private int orden;

    protected CategoriaSolicitud() {
    }

    public String getCodigo() {
        return codigo;
    }

    public String getNombre() {
        return nombre;
    }
}
