package com.lualmara.solutions.controller;

import com.lualmara.solutions.dto.CategoriaResponse;
import com.lualmara.solutions.repository.CategoriaSolicitudRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class CategoriaController {

    private final CategoriaSolicitudRepository categorias;

    public CategoriaController(CategoriaSolicitudRepository categorias) {
        this.categorias = categorias;
    }

    @GetMapping("/api/categorias")
    public List<CategoriaResponse> listar() {
        return categorias.findAllByOrderByOrdenAsc().stream().map(CategoriaResponse::de).toList();
    }
}
