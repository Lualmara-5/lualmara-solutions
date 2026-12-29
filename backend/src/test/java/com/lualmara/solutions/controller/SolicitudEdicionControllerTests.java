package com.lualmara.solutions.controller;

import com.lualmara.solutions.model.EstadoSolicitud;
import com.lualmara.solutions.identidad.Cuentas;
import com.lualmara.solutions.identidad.Rol;
import com.lualmara.solutions.model.Solicitud;
import com.lualmara.solutions.repository.SolicitudRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SolicitudEdicionControllerTests {

    private static final String RUTA_SOLICITUD = "/api/solicitudes/{id}";
    private static final String RUTA_ESTADO = RUTA_SOLICITUD + "/estado";
    private static final String TITULO_ORIGINAL = "Problema al ingresar";
    private static final String DESCRIPCION_ORIGINAL = "El formulario rechaza mis datos.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SolicitudRepository repositorio;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private Cuentas cuentas;

    @Autowired
    private org.springframework.jdbc.core.JdbcTemplate jdbc;

    private SesionDePrueba solicitante;
    private SesionDePrueba responsable;
    private Long solicitanteId;
    private Long responsableId;

    @BeforeEach
    void iniciarSesiones() throws Exception {
        cuentas.crear("edicion@empresaficticia.com", "Solicitante de prueba", SesionDePrueba.CLAVE);
        cuentas.crear("atencion@empresaficticia.com", "Responsable de prueba", SesionDePrueba.CLAVE);
        cuentas.actualizarRoles("atencion", java.util.Set.of(Rol.RESPONSABLE));
        solicitanteId = cuentas.loadUserByUsername("edicion").id();
        responsableId = cuentas.loadUserByUsername("atencion").id();
        solicitante = SesionDePrueba.entrar(mockMvc, "edicion");
        responsable = SesionDePrueba.entrar(mockMvc, "atencion");
    }

    @Test
    void editaSoloLosCamposEnviadosYLosPersiste() throws Exception {
        Long id = crearSolicitud();
        var fechaCreacion = consultarBase(id).getFechaCreacion();

        enviarPatch(RUTA_SOLICITUD, id, """
                {"titulo":"Título actualizado"}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.titulo").value("Título actualizado"))
                .andExpect(jsonPath("$.descripcion").value(DESCRIPCION_ORIGINAL))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"));

        asignarParaAtencion(id);
        cambiarEstado(id, EstadoSolicitud.EN_PROCESO).andExpect(status().isOk());
        enviarPatch(RUTA_SOLICITUD, id, """
                {"descripcion":"Descripción actualizada."}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_PROCESO"));

        Solicitud guardada = consultarBase(id);
        assertEquals("Título actualizado", guardada.getTitulo());
        assertEquals("Descripción actualizada.", guardada.getDescripcion());
        assertEquals(fechaCreacion, guardada.getFechaCreacion());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"titulo\":\"Título nuevo\",\"descripcion\":null}",
            "{\"titulo\":\"Título nuevo\",\"descripcion\":\"  \"}",
            "{\"estado\":\"RESUELTA\"}"
    })
    void rechazaEdicionesInvalidasSinCambiarLaSolicitud(String cuerpo) throws Exception {
        Long id = crearSolicitud();

        enviarPatch(RUTA_SOLICITUD, id, cuerpo)
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));

        Solicitud guardada = consultarBase(id);
        assertEquals(TITULO_ORIGINAL, guardada.getTitulo());
        assertEquals(DESCRIPCION_ORIGINAL, guardada.getDescripcion());
        assertEquals(EstadoSolicitud.PENDIENTE, guardada.getEstado());
    }

    @Test
    void rechazaUnTituloPorEncimaDelLimite() throws Exception {
        Long id = crearSolicitud();
        String cuerpo = "{\"titulo\":\"%s\"}".formatted("x".repeat(Solicitud.LONGITUD_MAXIMA_TITULO + 1));

        enviarPatch(RUTA_SOLICITUD, id, cuerpo)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores[0].campo").value("titulo"));
        assertEquals(TITULO_ORIGINAL, consultarBase(id).getTitulo());
    }

    @Test
    void permiteElFlujoDeEstadosYRepetirElEstadoActual() throws Exception {
        Long id = crearSolicitud();
        asignarParaAtencion(id);

        cambiarEstado(id, EstadoSolicitud.EN_PROCESO)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_PROCESO"));
        assertEquals(EstadoSolicitud.EN_PROCESO, consultarBase(id).getEstado());

        cambiarEstado(id, EstadoSolicitud.RESUELTA)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RESUELTA"));
        cambiarEstado(id, EstadoSolicitud.RESUELTA)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RESUELTA"));

        assertEquals(EstadoSolicitud.RESUELTA, consultarBase(id).getEstado());
    }

    @Test
    void devuelve409AlSaltarUnaEtapaYConservaElEstado() throws Exception {
        Long id = crearSolicitud();

        cambiarEstado(id, EstadoSolicitud.RESUELTA)
                .andExpect(status().isConflict())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(409));

        assertEquals(EstadoSolicitud.PENDIENTE, consultarBase(id).getEstado());
    }

    @Test
    void devuelve409AlReabrirOEditarUnaSolicitudResuelta() throws Exception {
        Long id = crearSolicitud();
        asignarParaAtencion(id);
        cambiarEstado(id, EstadoSolicitud.EN_PROCESO).andExpect(status().isOk());
        cambiarEstado(id, EstadoSolicitud.RESUELTA).andExpect(status().isOk());

        cambiarEstado(id, EstadoSolicitud.EN_PROCESO).andExpect(status().isConflict());
        enviarPatch(RUTA_SOLICITUD, id, "{\"titulo\":\"Edición rechazada\"}")
                .andExpect(status().isConflict());

        Solicitud guardada = consultarBase(id);
        assertEquals(EstadoSolicitud.RESUELTA, guardada.getEstado());
        assertEquals(TITULO_ORIGINAL, guardada.getTitulo());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"estado\":null}", "{\"estado\":\"DESCONOCIDO\"}", "{\"estado\":1}"})
    void devuelve400CuandoElEstadoEsInvalido(String cuerpo) throws Exception {
        Long id = crearSolicitud();

        enviarPatch(RUTA_ESTADO, id, cuerpo)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertEquals(EstadoSolicitud.PENDIENTE, consultarBase(id).getEstado());
    }

    @Test
    void ambosCambiosDevuelven404ParaUnIdInexistente() throws Exception {
        enviarPatch(RUTA_SOLICITUD, Long.MAX_VALUE, "{\"titulo\":\"Título nuevo\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
        cambiarEstado(Long.MAX_VALUE, EstadoSolicitud.EN_PROCESO)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    private Long crearSolicitud() {
        Long id = repositorio.saveAndFlush(new Solicitud(TITULO_ORIGINAL, DESCRIPCION_ORIGINAL, solicitanteId)).getId();
        jdbc.update("update solicitudes set responsable_id = ? where id = ?", responsableId, id);
        entityManager.clear();
        return id;
    }

    private Solicitud consultarBase(Long id) {
        entityManager.flush();
        entityManager.clear();
        return repositorio.findById(id).orElseThrow();
    }

    private ResultActions cambiarEstado(Long id, EstadoSolicitud estado) throws Exception {
        String cuerpo = estado == EstadoSolicitud.RESUELTA
                ? "{\"estado\":\"RESUELTA\",\"solucion\":\"Se corrigió el formulario.\"}"
                : "{\"estado\":\"%s\"}".formatted(estado);
        return enviarPatch(RUTA_ESTADO, id, cuerpo);
    }

    private void asignarParaAtencion(Long id) {
        entityManager.flush();
        jdbc.update("""
                update solicitudes set estado = 'ASIGNADA', categoria_codigo = 'ACCESO_CUENTAS' where id = ?
                """, id);
        entityManager.clear();
    }

    private ResultActions enviarPatch(String ruta, Long id, String cuerpo) throws Exception {
        var sesion = ruta.equals(RUTA_ESTADO) ? responsable : solicitante;
        return mockMvc.perform(sesion.aplicar(patch(ruta, id)).contentType(MediaType.APPLICATION_JSON).content(cuerpo));
    }
}
