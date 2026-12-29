package com.lualmara.solutions.controller;

import com.lualmara.solutions.service.CoordinacionService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/coordinacion")
public class CoordinacionController {

    private final CoordinacionService coordinacion;

    public CoordinacionController(CoordinacionService coordinacion) {
        this.coordinacion = coordinacion;
    }

    @GetMapping("/carga")
    public List<CoordinacionService.Carga> carga() {
        return coordinacion.cargarResponsables();
    }

    @GetMapping("/tiempos")
    public CoordinacionService.Tiempos tiempos(
            @RequestParam("desde") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam("hasta") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta
    ) {
        return coordinacion.medirTiempos(desde, hasta);
    }
}
