package com.lualmara.solutions.dto;

import com.lualmara.solutions.model.CategoriaSolicitud;

public record CategoriaResponse(String codigo, String nombre) {

    public static CategoriaResponse de(CategoriaSolicitud categoria) {
        return new CategoriaResponse(categoria.getCodigo(), categoria.getNombre());
    }
}
