package com.lualmara.solutions.repository;

import com.lualmara.solutions.model.EstadoSolicitud;
import com.lualmara.solutions.model.Solicitud;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@ImportAutoConfiguration(FlywayAutoConfiguration.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class SolicitudRepositoryTests {

    @Autowired
    private SolicitudRepository repositorio;

    @Autowired
    private EntityManager entityManager;

    @Test
    void guardaYConsultaUnaSolicitudPorId() {
        var solicitud = new Solicitud("Error al ingresar", "El formulario rechaza mis datos.");

        Solicitud guardada = repositorio.saveAndFlush(solicitud);
        assertNotNull(guardada.getId());
        entityManager.clear();

        Solicitud consultada = repositorio.findById(guardada.getId()).orElseThrow();

        assertEquals(guardada.getId(), consultada.getId());
        assertEquals(solicitud.getTitulo(), consultada.getTitulo());
        assertEquals(solicitud.getDescripcion(), consultada.getDescripcion());
        assertEquals(EstadoSolicitud.PENDIENTE, consultada.getEstado());
        // PostgreSQL guarda el instante con precisión de microsegundos.
        Duration diferencia = Duration.between(solicitud.getFechaCreacion(), consultada.getFechaCreacion()).abs();
        assertTrue(diferencia.compareTo(Duration.ofNanos(1_000)) < 0);
    }
}
