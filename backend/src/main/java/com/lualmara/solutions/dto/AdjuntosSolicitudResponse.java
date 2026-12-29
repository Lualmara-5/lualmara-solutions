package com.lualmara.solutions.dto;

import java.time.Instant;
import java.util.List;

public record AdjuntosSolicitudResponse(boolean puedeSubir, boolean retiroRequiereMotivo, List<Adjunto> archivos) {

    public record Adjunto(Long id, String nombre, long tamano, String autor, Instant fecha, boolean puedeRetirar) {
    }
}
