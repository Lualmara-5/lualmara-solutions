package com.lualmara.solutions.dto;

import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import static com.lualmara.solutions.model.CategoriaSolicitud.LONGITUD_MAXIMA_CODIGO;
import static com.lualmara.solutions.model.Solicitud.LONGITUD_MAXIMA_DESCRIPCION;
import static com.lualmara.solutions.model.Solicitud.LONGITUD_MAXIMA_TITULO;

public class EditarSolicitudRequest {

    private static final String TEXTO_NO_VACIO = "(?s).*\\P{javaWhitespace}.*";

    @Pattern(regexp = TEXTO_NO_VACIO, message = "El título debe contener texto.")
    @Size(max = LONGITUD_MAXIMA_TITULO, message = "El título admite hasta {max} caracteres.")
    private String titulo;

    @Pattern(regexp = TEXTO_NO_VACIO, message = "La descripción debe contener texto.")
    @Size(max = LONGITUD_MAXIMA_DESCRIPCION, message = "La descripción admite hasta {max} caracteres.")
    private String descripcion;

    @Pattern(regexp = TEXTO_NO_VACIO, message = "Selecciona una categoría.")
    @Size(max = LONGITUD_MAXIMA_CODIGO, message = "El código de categoría es demasiado largo.")
    private String categoria;

    public String getTitulo() {
        return titulo;
    }

    @JsonSetter(nulls = Nulls.FAIL)
    public void setTitulo(String titulo) {
        this.titulo = titulo;
    }

    public String getDescripcion() {
        return descripcion;
    }

    @JsonSetter(nulls = Nulls.FAIL)
    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }

    public String getCategoria() {
        return categoria;
    }

    @JsonSetter(nulls = Nulls.FAIL)
    public void setCategoria(String categoria) {
        this.categoria = categoria;
    }
}
