package com.lualmara.solutions.exception;

public class SolicitudNoEncontradaException extends RuntimeException {

    public SolicitudNoEncontradaException(Long id) {
        super("No existe una solicitud con el ID " + id + ".");
    }
}
