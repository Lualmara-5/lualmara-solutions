package com.lualmara.solutions.controller;

import com.jayway.jsonpath.JsonPath;
import com.lualmara.solutions.identidad.Cuentas;
import com.lualmara.solutions.identidad.Rol;
import com.lualmara.solutions.service.RecordatoriosSolucionService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.recordatorios.festivos=2026-12-07")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class NotificacionesControllerTests {

    private static final String AVISOS = "/api/notificaciones";
    private static final String SOLICITUDES = "/api/solicitudes";
    private static final String CATEGORIA = "DOCUMENTOS_CERTIFICADOS";

    @Autowired MockMvc mvc;
    @Autowired Cuentas cuentas;
    @Autowired EntityManager entidad;
    @Autowired JdbcTemplate jdbc;
    @Autowired RecordatoriosSolucionService recordatorios;

    private SesionDePrueba solicitante;
    private SesionDePrueba david;
    private SesionDePrueba eva;
    private SesionDePrueba paula;
    private SesionDePrueba isabel;

    @BeforeEach
    void prepararCuentas() throws Exception {
        solicitante = cuenta("solicitante", Set.of());
        david = cuenta("david", Set.of(Rol.COORDINADOR));
        eva = cuenta("eva", Set.of(Rol.COORDINADOR));
        paula = cuenta("paula", Set.of(Rol.RESPONSABLE));
        isabel = cuenta("isabel", Set.of(Rol.RESPONSABLE));
    }

    @Test
    void distribuyeAvisosAgrupaActividadYRegistraLecturasPorDestinatario() throws Exception {
        mvc.perform(get(AVISOS)).andExpect(status().isUnauthorized());
        String caso = crear(solicitante);
        assertEquals(List.of("SOLICITUD_CREADA"), tipos(david));
        assertEquals(List.of("SOLICITUD_CREADA"), tipos(eva));
        assertEquals(List.of(), tipos(solicitante));
        mvc.perform(david.aplicar(get(AVISOS).param("tamano", "0"))).andExpect(status().isBadRequest());

        long aviso = JsonPath.<Number>read(listado(david), "$.contenido[0].id").longValue();
        mvc.perform(eva.aplicar(post(AVISOS + "/" + aviso + "/lectura"))).andExpect(status().isNotFound());
        mvc.perform(david.aplicar(post(AVISOS + "/" + aviso + "/lectura"))).andExpect(status().isNoContent());
        mvc.perform(david.aplicar(post(AVISOS + "/" + aviso + "/lectura"))).andExpect(status().isNoContent());
        mvc.perform(david.aplicar(get(AVISOS))).andExpect(jsonPath("$.noLeidas").value(0))
                .andExpect(jsonPath("$.contenido[0].leida").value(true));

        asignar(caso, "paula", "");
        assertEquals(List.of("ASIGNADA"), tipos(solicitante));
        assertEquals(List.of("ASIGNADA"), tipos(paula));
        prioridad(caso, "ALTA");
        prioridad(caso, "CRITICA");
        prioridad(caso, "ALTA");
        assertEquals(List.of("PRIORIDAD_CRITICA", "PRIORIDAD_ALTA", "ASIGNADA"), tipos(paula));

        estado(caso, paula, "{\"estado\":\"EN_PROCESO\"}");
        operar(paula, post(caso + "/comentarios"), "{\"mensaje\":\"Mensaje interno de prueba\"}")
                .andExpect(status().isNoContent());
        byte[] png = Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jL0sAAAAASUVORK5CYII=");
        mvc.perform(david.aplicar(multipart(caso + "/adjuntos")
                        .file(new MockMultipartFile("archivo", "evidencia.png", "image/png", png))))
                .andExpect(status().isCreated());
        mvc.perform(solicitante.aplicar(get(AVISOS).param("tamano", "1"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(2)).andExpect(jsonPath("$.noLeidas").value(2))
                .andExpect(jsonPath("$.contenido[0].tipo").value("ACTIVIDAD_NUEVA"))
                .andExpect(jsonPath("$.contenido[0].cantidad").value(2));
        assertFalse(listado(solicitante).contains("Mensaje interno de prueba"));
        assertFalse(listado(solicitante).contains("evidencia.png"));
        assertEquals("ADJUNTO_NUEVO", tipos(paula).getFirst());

        estado(caso, paula, "{\"estado\":\"RESUELTA\",\"solucion\":\"Atendido\"}");
        estado(caso, paula, "{\"estado\":\"RESUELTA\",\"solucion\":\"Atendido\"}");
        assertEquals(List.of("SOLUCION_REGISTRADA", "ACTIVIDAD_NUEVA", "ASIGNADA"), tipos(solicitante));
        operar(solicitante, post(caso + "/decision"),
                "{\"estado\":\"REABIERTA\",\"revisionResolucion\":1,\"motivo\":\"Problema pendiente\"}")
                .andExpect(status().isOk());
        assertEquals("REABIERTA", tipos(paula).getFirst());

        estado(caso, paula, "{\"estado\":\"EN_PROCESO\"}");
        estado(caso, paula, "{\"estado\":\"RESUELTA\",\"solucion\":\"Atendido de nuevo\"}");
        operar(solicitante, post(caso + "/decision"), "{\"estado\":\"CERRADA\",\"revisionResolucion\":2}")
                .andExpect(status().isOk());
        assertEquals("CERRADA", tipos(paula).getFirst());

        mvc.perform(paula.aplicar(post(AVISOS + "/lectura"))).andExpect(status().isNoContent());
        mvc.perform(paula.aplicar(get(AVISOS))).andExpect(jsonPath("$.noLeidas").value(0));
        mvc.perform(solicitante.aplicar(get(AVISOS))).andExpect(jsonPath("$.noLeidas").value(4));
    }

    @Test
    void avisaPeticionesYDecisionesYFiltraElAccesoTrasReasignar() throws Exception {
        String propio = crear(david);
        assertEquals(List.of(), tipos(david));
        assertEquals(List.of("SOLICITUD_CREADA"), tipos(eva));
        operar(eva, post(propio + "/cancelacion"),
                "{\"motivo\":\"REGISTRO_ERRONEO\",\"justificacion\":\"Caso de prueba\"}")
                .andExpect(status().isOk());
        assertEquals(List.of("CANCELADA"), tipos(david));

        String caso = crear(solicitante);
        asignar(caso, "paula", "");
        long aviso = JsonPath.<Number>read(listado(paula), "$.contenido[0].id").longValue();
        estado(caso, paula, "{\"estado\":\"EN_PROCESO\"}");
        String reduccion = respuesta(operar(paula, post(caso + "/reduccion-capacidad"),
                "{\"limite\":1,\"motivo\":\"Carga elevada\"}").andExpect(status().isOk()));
        assertEquals("REDUCCION_SOLICITADA", tipos(david).getFirst());
        assertEquals("REDUCCION_SOLICITADA", tipos(eva).getFirst());
        assertEquals(List.of("ASIGNADA"), tipos(paula));
        long reduccionId = JsonPath.<Number>read(reduccion, "$.reduccionCapacidad.id").longValue();
        operar(eva, post(caso + "/reduccion-capacidad/decision"),
                "{\"reduccionId\":%d,\"aprobada\":false}".formatted(reduccionId)).andExpect(status().isOk());
        assertEquals("REDUCCION_RECHAZADA", tipos(paula).getFirst());

        String peticion = respuesta(operar(paula, post(caso + "/pedir-reasignacion"),
                "{\"motivo\":\"Necesito otra especialidad\"}").andExpect(status().isOk()));
        assertEquals("REASIGNACION_SOLICITADA", tipos(david).getFirst());
        assertEquals("REASIGNACION_SOLICITADA", tipos(eva).getFirst());
        long peticionId = JsonPath.<Number>read(peticion, "$.reasignacionPendienteId").longValue();
        asignar(caso, "isabel", ",\"reasignacionId\":" + peticionId);
        mvc.perform(paula.aplicar(get(AVISOS))).andExpect(jsonPath("$.totalElementos").value(0))
                .andExpect(jsonPath("$.noLeidas").value(0));
        mvc.perform(paula.aplicar(post(AVISOS + "/" + aviso + "/lectura"))).andExpect(status().isNotFound());
        assertEquals("REASIGNADA", tipos(isabel).getFirst());
        assertEquals("REASIGNADA", tipos(solicitante).getFirst());

        operar(david, post(caso + "/cancelacion"),
                "{\"motivo\":\"RETIRO_SOLICITADO\",\"justificacion\":\"Retiro solicitado por la cuenta\"}")
                .andExpect(status().isOk());
        assertEquals("CANCELADA", tipos(isabel).getFirst());
        assertEquals("CANCELADA", tipos(solicitante).getFirst());
    }

    @Test
    void programaRecordatoriosPorRevisionYOmiteElFestivoYElFinDeSemana() throws Exception {
        String caso = crear(solicitante);
        asignar(caso, "paula", "");
        resolverConFecha(caso, "2026-12-04T20:00:00Z");

        revisarRecordatorios("2026-12-09T17:00:00Z");
        revisarRecordatorios("2026-12-10T13:59:59Z");
        assertEquals(List.of(), recordatoriosVisibles(solicitante));

        revisarRecordatorios("2026-12-10T14:00:00Z");
        revisarRecordatorios("2026-12-10T14:15:00Z");
        assertEquals(List.of("RECORDATORIO_SOLUCION_3"), recordatoriosVisibles(solicitante));
        assertEquals(List.of(), recordatoriosVisibles(paula));
        assertEquals(List.of(), recordatoriosVisibles(david));
        long primerAviso = JsonPath.<Number>read(listado(solicitante), "$.contenido[0].id").longValue();

        operar(solicitante, post(caso + "/decision"),
                "{\"estado\":\"REABIERTA\",\"revisionResolucion\":1,\"motivo\":\"El problema continúa\"}")
                .andExpect(status().isOk());
        entidad.flush();
        assertEquals(List.of(), recordatoriosVisibles(solicitante));
        mvc.perform(solicitante.aplicar(post(AVISOS + "/" + primerAviso + "/lectura")))
                .andExpect(status().isNotFound());

        resolverConFecha(caso, "2026-12-15T20:00:00Z");
        revisarRecordatorios("2026-12-16T15:00:00Z");
        assertEquals(List.of(), recordatoriosVisibles(solicitante));
        revisarRecordatorios("2026-12-18T14:00:00Z");
        revisarRecordatorios("2026-12-23T16:00:00Z");
        assertEquals(List.of("RECORDATORIO_SOLUCION_3"), recordatoriosVisibles(solicitante));
        revisarRecordatorios("2026-12-24T14:00:00Z");
        revisarRecordatorios("2026-12-28T14:00:00Z");
        assertEquals(List.of("RECORDATORIO_SOLUCION_7", "RECORDATORIO_SOLUCION_3"), recordatoriosVisibles(solicitante));
        assertEquals(3, contarRecordatorios(caso));
        mvc.perform(solicitante.aplicar(get(caso))).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RESUELTA"))
                .andExpect(jsonPath("$.revisionResolucion").value(2));
    }

    @Test
    void recuperaAvisosVencidosSoloSiLaSolucionSiguePendiente() throws Exception {
        String confirmado = crear(solicitante);
        asignar(confirmado, "paula", "");
        resolverConFecha(confirmado, "2026-12-04T20:00:00Z");
        operar(solicitante, post(confirmado + "/decision"),
                "{\"estado\":\"CERRADA\",\"revisionResolucion\":1}").andExpect(status().isOk());
        entidad.flush();

        String pendiente = crear(solicitante);
        asignar(pendiente, "paula", "");
        resolverConFecha(pendiente, "2026-12-04T20:00:00Z");
        revisarRecordatorios("2026-12-17T14:00:00Z");
        revisarRecordatorios("2026-12-18T14:00:00Z");

        assertEquals(0, contarRecordatorios(confirmado));
        assertEquals(2, contarRecordatorios(pendiente));
        operar(solicitante, post(pendiente + "/decision"),
                "{\"estado\":\"CERRADA\",\"revisionResolucion\":1}").andExpect(status().isOk());
        entidad.flush();
        revisarRecordatorios("2026-12-30T14:00:00Z");
        assertEquals(2, contarRecordatorios(pendiente));
        assertEquals(List.of(), recordatoriosVisibles(solicitante));
    }

    private void resolverConFecha(String caso, String iso) throws Exception {
        estado(caso, paula, "{\"estado\":\"EN_PROCESO\"}");
        estado(caso, paula, "{\"estado\":\"RESUELTA\",\"solucion\":\"Trabajo completado\"}");
        entidad.flush();
        jdbc.update("""
                UPDATE cambios_estado_solicitud SET fecha = ?
                WHERE id = (
                    SELECT id FROM cambios_estado_solicitud WHERE solicitud_id = ? AND estado_nuevo = 'RESUELTA'
                    ORDER BY id DESC LIMIT 1
                )
                """, Timestamp.from(Instant.parse(iso)), idCaso(caso));
    }

    private void revisarRecordatorios(String iso) {
        recordatorios.generarLote(Instant.parse(iso));
    }

    private List<String> recordatoriosVisibles(SesionDePrueba sesion) throws Exception {
        return tipos(sesion).stream().filter(tipo -> tipo.startsWith("RECORDATORIO_SOLUCION_")).toList();
    }

    private int contarRecordatorios(String caso) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM notificaciones_solicitud
                WHERE solicitud_id = ? AND revision_resolucion IS NOT NULL
                """, Integer.class, idCaso(caso));
    }

    private static long idCaso(String caso) {
        return Long.parseLong(caso.substring(caso.lastIndexOf('/') + 1));
    }

    private SesionDePrueba cuenta(String usuario, Set<Rol> roles) throws Exception {
        cuentas.crear(usuario + "@empresaficticia.com", usuario, SesionDePrueba.CLAVE);
        cuentas.actualizarRoles(usuario, roles);
        if (roles.contains(Rol.RESPONSABLE)) {
            cuentas.actualizarEspecialidades(usuario, Set.of(CATEGORIA));
        }
        return SesionDePrueba.entrar(mvc, usuario);
    }

    private String crear(SesionDePrueba autor) throws Exception {
        String creada = respuesta(operar(autor, post(SOLICITUDES),
                "{\"titulo\":\"Prueba\",\"descripcion\":\"Detalle\",\"categoria\":\"%s\"}".formatted(CATEGORIA))
                .andExpect(status().isCreated()));
        return SOLICITUDES + "/" + JsonPath.<Number>read(creada, "$.id").longValue();
    }

    private void asignar(String caso, String responsable, String extra) throws Exception {
        operar(david, post(caso + "/asignacion"), "{\"categoria\":\"%s\",\"responsableId\":\"%s\"%s}"
                .formatted(CATEGORIA, cuentas.loadUserByUsername(responsable).id(), extra)).andExpect(status().isOk());
        // Las peticiones de prueba comparten transacción y la bandeja consulta con JDBC.
        entidad.flush();
    }

    private void estado(String caso, SesionDePrueba sesion, String datos) throws Exception {
        operar(sesion, patch(caso + "/estado"), datos).andExpect(status().isOk());
    }

    private void prioridad(String caso, String prioridad) throws Exception {
        operar(david, patch(caso + "/prioridad"),
                "{\"prioridad\":\"%s\",\"motivo\":\"Cambio de impacto\"}".formatted(prioridad)).andExpect(status().isOk());
    }

    private List<String> tipos(SesionDePrueba sesion) throws Exception {
        return JsonPath.read(listado(sesion), "$.contenido[*].tipo");
    }

    private String listado(SesionDePrueba sesion) throws Exception {
        return respuesta(mvc.perform(sesion.aplicar(get(AVISOS))).andExpect(status().isOk()));
    }

    private ResultActions operar(SesionDePrueba sesion, MockHttpServletRequestBuilder peticion, String datos)
            throws Exception {
        return mvc.perform(sesion.aplicar(peticion).contentType(MediaType.APPLICATION_JSON).content(datos));
    }

    private static String respuesta(ResultActions peticion) throws Exception {
        return peticion.andReturn().getResponse().getContentAsString();
    }
}
