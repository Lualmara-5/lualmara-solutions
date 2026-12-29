package com.lualmara.solutions.identidad;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.Set;

public class UsuarioAutenticado extends User {

    private final Long id;
    private final long revision;
    private final Perfil perfil;

    UsuarioAutenticado(String usuario, Cuenta cuenta) {
        super(usuario, cuenta.claveHash,
                cuenta.roles.stream().map(rol -> new SimpleGrantedAuthority("ROLE_" + rol.name())).toList());
        id = cuenta.id;
        revision = cuenta.revision;
        perfil = new Perfil(usuario, cuenta.correo, cuenta.nombre, Set.copyOf(cuenta.roles));
    }

    public Long id() {
        return id;
    }

    long revision() {
        return revision;
    }

    public Perfil perfil() {
        return perfil;
    }

    public boolean tiene(Rol rol) {
        return perfil.roles().contains(rol);
    }

    public record Perfil(String usuario, String correo, String nombre, Set<Rol> roles) implements java.io.Serializable {
    }
}
