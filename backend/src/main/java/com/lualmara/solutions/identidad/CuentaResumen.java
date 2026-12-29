package com.lualmara.solutions.identidad;

import java.util.List;

record CuentaResumen(String id, String usuario, String correo, String nombre, List<Rol> roles) {

    static CuentaResumen de(Cuenta cuenta) {
        return new CuentaResumen(cuenta.id.toString(), cuenta.correo.substring(0, cuenta.correo.indexOf('@')),
                cuenta.correo, cuenta.nombre, cuenta.roles.stream().sorted().toList());
    }
}
