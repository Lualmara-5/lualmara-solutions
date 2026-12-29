package com.lualmara.solutions;

import com.lualmara.solutions.exception.ConflictoSolicitudException;
import com.lualmara.solutions.identidad.Cuentas;
import com.lualmara.solutions.identidad.Rol;
import com.lualmara.solutions.model.EstadoSolicitud;
import com.lualmara.solutions.model.Solicitud;
import com.lualmara.solutions.repository.SolicitudRepository;
import com.lualmara.solutions.service.SolicitudService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest
@ActiveProfiles("test")
class BackendApplicationTests {

    @Autowired
    private SolicitudService servicio;

    @Autowired
    private Cuentas cuentas;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Autowired
    private SolicitudRepository repositorio;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Test
    void contextLoads() {
    }

    @Test
    @Transactional
    void creaUnaSolicitudConElServicioYLaRecuperaDePostgreSQL() {
        String titulo = "Error al ingresar";
        String descripcion = "El formulario rechaza mis datos.";

        cuentas.crear("persistencia@empresaficticia.com", "Persistencia", "Clave-para-pruebas");
        var usuario = cuentas.loadUserByUsername("persistencia");
        Solicitud creada = servicio.crear(usuario, titulo, descripcion, "ACCESO_CUENTAS");
        assertNotNull(creada.getId());
        entityManager.flush();
        entityManager.clear();

        Solicitud consultada = repositorio.findById(creada.getId()).orElseThrow();
        assertEquals(titulo, consultada.getTitulo());
        assertEquals(descripcion, consultada.getDescripcion());
        assertEquals(EstadoSolicitud.PENDIENTE, consultada.getEstado());
        assertEquals("ACCESO_CUENTAS", consultada.getCategoria().getCodigo());
    }

    @Test
    void revierteUnaEdicionEnviadaAPostgreSQLSiLaTransicionFalla() {
        String tituloOriginal = "Título antes de la transacción";
        String tituloTemporal = "Título durante la transacción";
        String sufijo = java.util.UUID.randomUUID().toString();
        String nombreSolicitante = "solicitante-" + sufijo;
        String nombreResponsable = "responsable-" + sufijo;
        cuentas.crear(nombreSolicitante + "@empresaficticia.com", "Solicitante", "Clave-para-pruebas");
        cuentas.crear(nombreResponsable + "@empresaficticia.com", "Responsable", "Clave-para-pruebas");
        cuentas.actualizarRoles(nombreResponsable, java.util.Set.of(Rol.RESPONSABLE));
        var solicitante = cuentas.loadUserByUsername(nombreSolicitante);
        var responsable = cuentas.loadUserByUsername(nombreResponsable);
        Long id = servicio.crear(solicitante, tituloOriginal, "Descripción de la prueba de rollback.", "OTROS").getId();
        jdbc.update("update solicitudes set responsable_id = ? where id = ?", responsable.id(), id);
        TransactionTemplate transaccion = new TransactionTemplate(transactionManager);

        try {
            assertThrows(ConflictoSolicitudException.class, () -> transaccion.executeWithoutResult(estado -> {
                servicio.editar(solicitante, id, tituloTemporal, null, "DOCUMENTOS_CERTIFICADOS");
                entityManager.flush();
                entityManager.clear();
                assertEquals(tituloTemporal, repositorio.findById(id).orElseThrow().getTitulo());

                servicio.cambiarEstado(responsable, id, EstadoSolicitud.RESUELTA, "Solución de prueba.");
            }));

            Solicitud despues = repositorio.findById(id).orElseThrow();
            assertEquals(tituloOriginal, despues.getTitulo());
            assertEquals(EstadoSolicitud.PENDIENTE, despues.getEstado());
            assertEquals("OTROS", despues.getCategoria().getCodigo());
        } finally {
            repositorio.deleteById(id);
            jdbc.update("delete from cambios_roles where cuenta_id in (?, ?)", solicitante.id(), responsable.id());
            jdbc.update("delete from cuenta_roles where cuenta_id in (?, ?)", solicitante.id(), responsable.id());
            jdbc.update("delete from cuentas where id in (?, ?)", solicitante.id(), responsable.id());
        }
    }

}
