package com.lualmara.solutions.model;

import com.lualmara.solutions.exception.ConflictoSolicitudException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SolicitudTests {

    @ParameterizedTest
    @CsvSource({
            "PENDIENTE, PENDIENTE, true",
            "PENDIENTE, EN_PROCESO, false",
            "PENDIENTE, RESUELTA, false",
            "ASIGNADA, EN_PROCESO, true",
            "ASIGNADA, RESUELTA, false",
            "EN_PROCESO, PENDIENTE, false",
            "EN_PROCESO, EN_PROCESO, true",
            "EN_PROCESO, RESUELTA, true",
            "RESUELTA, PENDIENTE, false",
            "RESUELTA, EN_PROCESO, false",
            "RESUELTA, RESUELTA, true"
    })
    void aplicaLaMatrizDeEstados(EstadoSolicitud inicial, EstadoSolicitud destino, boolean permitida) {
        Solicitud solicitud = new Solicitud("Problema de acceso", "Detalle del problema.");
        if (inicial != EstadoSolicitud.PENDIENTE) {
            solicitud.asignar(null, 1L);
        }
        if (inicial == EstadoSolicitud.EN_PROCESO || inicial == EstadoSolicitud.RESUELTA) {
            solicitud.cambiarEstado(EstadoSolicitud.EN_PROCESO);
        }
        if (inicial == EstadoSolicitud.RESUELTA) {
            solicitud.cambiarEstado(EstadoSolicitud.RESUELTA);
        }

        if (permitida) {
            solicitud.cambiarEstado(destino);
            assertEquals(destino, solicitud.getEstado());
        } else {
            assertThrows(ConflictoSolicitudException.class, () -> solicitud.cambiarEstado(destino));
            assertEquals(inicial, solicitud.getEstado());
        }
    }

    @Test
    void conservaAmbosTextosCuandoUnoDeLosCambiosEsInvalido() {
        Solicitud solicitud = new Solicitud("Título original", "Descripción original.");

        assertThrows(IllegalArgumentException.class, () -> solicitud.editar("Título nuevo", "  "));

        assertEquals("Título original", solicitud.getTitulo());
        assertEquals("Descripción original.", solicitud.getDescripcion());
    }

    @Test
    void conservaLosTextosEnElLimiteDeLongitud() {
        String titulo = "t".repeat(Solicitud.LONGITUD_MAXIMA_TITULO);
        String descripcion = "d".repeat(Solicitud.LONGITUD_MAXIMA_DESCRIPCION);
        Solicitud solicitud = new Solicitud(titulo, descripcion);

        assertEquals(titulo, solicitud.getTitulo());
        assertEquals(descripcion, solicitud.getDescripcion());
    }
}
