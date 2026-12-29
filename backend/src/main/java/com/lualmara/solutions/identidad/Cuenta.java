package com.lualmara.solutions.identidad;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "cuentas")
class Cuenta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    Long id;

    @Column(nullable = false, unique = true, length = 254)
    String correo;

    @Column(nullable = false, length = 120)
    String nombre;

    @Column(name = "clave_hash", nullable = false)
    String claveHash;

    @Column(nullable = false)
    long revision;

    @Column(nullable = false)
    boolean disponible = true;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "cuenta_roles", joinColumns = @JoinColumn(name = "cuenta_id"))
    @Column(name = "rol", nullable = false, length = 20)
    @Enumerated(EnumType.STRING)
    Set<Rol> roles = EnumSet.of(Rol.TRABAJADOR);

    @ElementCollection
    @CollectionTable(name = "cuenta_categorias", joinColumns = @JoinColumn(name = "cuenta_id"))
    @Column(name = "categoria_codigo", nullable = false, length = 40)
    Set<String> especialidades = new HashSet<>();

    protected Cuenta() {
    }

    Cuenta(String correo, String nombre, String claveHash) {
        this.correo = correo;
        this.nombre = nombre;
        this.claveHash = claveHash;
    }
}
