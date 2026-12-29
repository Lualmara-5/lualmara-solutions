package com.lualmara.solutions.identidad;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/usuarios")
class UsuariosController {

    private final Cuentas cuentas;

    UsuariosController(Cuentas cuentas) {
        this.cuentas = cuentas;
    }

    @GetMapping
    List<CuentaResumen> listar(@AuthenticationPrincipal UsuarioAutenticado administrador) {
        return cuentas.listarUsuarios(administrador);
    }

    @PutMapping("/{id}/roles/{rol}")
    CuentaResumen actualizarRol(
            @AuthenticationPrincipal UsuarioAutenticado administrador,
            @PathVariable("id") Long id,
            @PathVariable("rol") Rol rol,
            @Valid @RequestBody CambioRol cambio
    ) {
        return cuentas.actualizarRol(administrador, id, rol, cambio.asignado());
    }

    record CambioRol(@NotNull Boolean asignado) {
    }
}
