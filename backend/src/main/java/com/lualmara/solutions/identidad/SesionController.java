package com.lualmara.solutions.identidad;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sesion")
class SesionController {

    private final Cuentas cuentas;

    SesionController(Cuentas cuentas) {
        this.cuentas = cuentas;
    }

    @GetMapping("/csrf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void prepararCsrf(CsrfToken token) {
        token.getToken();
    }

    @GetMapping("/perfil")
    UsuarioAutenticado.Perfil perfil(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return usuario.perfil();
    }

    @GetMapping("/perfil/disponibilidad")
    Cuentas.Disponibilidad disponibilidad(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return cuentas.disponibilidad(usuario);
    }

    @PatchMapping("/perfil/disponibilidad")
    Cuentas.Disponibilidad cambiarDisponibilidad(@AuthenticationPrincipal UsuarioAutenticado usuario,
                                         @Valid @RequestBody Disponibilidad datos) {
        return cuentas.cambiarDisponibilidad(usuario, datos.disponible());
    }

    record Disponibilidad(@NotNull(message = "Indica si estás disponible.") Boolean disponible) {
    }
}
