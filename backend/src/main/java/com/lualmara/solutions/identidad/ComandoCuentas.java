package com.lualmara.solutions.identidad;

import java.io.Console;
import java.nio.CharBuffer;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

public final class ComandoCuentas {

    private ComandoCuentas() {
    }

    public static void ejecutar(Cuentas cuentas, String[] argumentos) {
        if (argumentos.length == 4 && argumentos[1].equals("crear")) {
            Console consola = System.console();
            if (consola == null) {
                throw new IllegalStateException("Ejecuta el comando desde una terminal interactiva.");
            }
            char[] clave = consola.readPassword("Contraseña inicial: ");
            if (clave == null) {
                throw new IllegalArgumentException("Se requiere una contraseña.");
            }
            try {
                cuentas.crear(argumentos[2], argumentos[3], CharBuffer.wrap(clave));
            } finally {
                Arrays.fill(clave, '\0');
            }
            System.out.println("Cuenta creada con el rol TRABAJADOR.");
        } else if (argumentos.length >= 3 && argumentos[1].equals("roles")) {
            Set<Rol> roles = EnumSet.noneOf(Rol.class);
            for (int indice = 3; indice < argumentos.length; indice++) {
                Rol rol = Rol.valueOf(argumentos[indice]);
                if (rol == Rol.TRABAJADOR) {
                    throw new IllegalArgumentException("TRABAJADOR se conserva automáticamente.");
                }
                roles.add(rol);
            }
            cuentas.actualizarRoles(argumentos[2], roles);
            System.out.println("Roles de la cuenta actualizados.");
        } else if (argumentos.length >= 3 && argumentos[1].equals("especialidades")) {
            cuentas.actualizarEspecialidades(argumentos[2],
                    Set.copyOf(Arrays.asList(argumentos).subList(3, argumentos.length)));
            System.out.println("Categorías del responsable actualizadas.");
        } else {
            throw new IllegalArgumentException("""
                    Uso: cuentas crear correo "Nombre completo"
                         cuentas roles usuario [COORDINADOR] [RESPONSABLE] [ADMINISTRADOR]
                         cuentas especialidades usuario [CODIGO_CATEGORIA ...]
                    """);
        }
    }
}
