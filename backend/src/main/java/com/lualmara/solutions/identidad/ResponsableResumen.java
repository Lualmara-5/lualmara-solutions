package com.lualmara.solutions.identidad;

public record ResponsableResumen(String id, String nombre) {

    static ResponsableResumen de(Cuenta cuenta) {
        return new ResponsableResumen(cuenta.id.toString(), cuenta.nombre);
    }
}
