package com.lualmara.solutions.controller;

import com.lualmara.solutions.dto.PaginaNotificacionesResponse;
import com.lualmara.solutions.identidad.UsuarioAutenticado;
import com.lualmara.solutions.service.NotificacionesService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/notificaciones")
public class NotificacionesController {

    private final NotificacionesService servicio;

    public NotificacionesController(NotificacionesService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public PaginaNotificacionesResponse listar(@AuthenticationPrincipal UsuarioAutenticado usuario,
            @RequestParam(name = "pagina", defaultValue = "0") int pagina,
            @RequestParam(name = "tamano", defaultValue = "20") int tamano) {
        if (pagina < 0 || tamano < 1 || tamano > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La página debe ser mayor o igual a 0 y el tamaño debe estar entre 1 y 100.");
        }
        return servicio.listar(usuario, pagina, tamano);
    }

    @PostMapping("/{id}/lectura")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void marcarLeida(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id) {
        servicio.marcarLeida(usuario, id);
    }

    @PostMapping("/lectura")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void marcarTodasLeidas(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        servicio.marcarTodasLeidas(usuario);
    }
}
