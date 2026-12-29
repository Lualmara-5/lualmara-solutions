package com.lualmara.solutions.model;

import com.lualmara.solutions.identidad.Rol;

public enum AmbitoSolicitudes {
    PROPIAS(Rol.TRABAJADOR),
    TODAS(Rol.COORDINADOR),
    ASIGNADAS(Rol.RESPONSABLE),
    PENDIENTES_ASIGNACION(Rol.COORDINADOR);

    private final Rol rol;

    AmbitoSolicitudes(Rol rol) {
        this.rol = rol;
    }

    public Rol rol() {
        return rol;
    }
}
