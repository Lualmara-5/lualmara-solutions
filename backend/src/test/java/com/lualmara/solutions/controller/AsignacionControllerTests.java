package com.lualmara.solutions.controller;

import com.jayway.jsonpath.JsonPath;
import com.lualmara.solutions.identidad.Cuentas;
import com.lualmara.solutions.identidad.Rol;
import com.lualmara.solutions.repository.SolicitudRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

import static com.lualmara.solutions.controller.SesionDePrueba.CLAVE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AsignacionControllerTests {

    private static final String BASE = "/api/solicitudes";
    private static final String DOCUMENTOS = "DOCUMENTOS_CERTIFICADOS";
    private static final String VACACIONES = "VACACIONES_PERMISOS";

    @Autowired MockMvc mvc;
    @Autowired Cuentas cuentas;
    @Autowired JdbcTemplate jdbc;
    @Autowired SolicitudRepository solicitudes;

    @BeforeEach
    void prepararCuentas() {
        crearCuenta("solicitante", "Solicitante", Set.of(Rol.RESPONSABLE), DOCUMENTOS);
        crearCuenta("coordinacion", "Coordinación", Set.of(Rol.COORDINADOR), null);
        crearCuenta("pauburitica", "Paula Buriticá", Set.of(Rol.RESPONSABLE), DOCUMENTOS);
        crearCuenta("vacaciones", "Vacaciones", Set.of(Rol.RESPONSABLE), VACACIONES);
    }

    @Test
    void atiendeComentaYResuelveConLasCuentasDemo() throws Exception {
        crearCuenta("luimartinezra", "Luis Martínez", Set.of(), null);
        crearCuenta("secadavid", "David", Set.of(Rol.COORDINADOR), null);
        var luis = SesionDePrueba.entrar(mvc, "luimartinezra");
        var david = SesionDePrueba.entrar(mvc, "secadavid");
        var paula = SesionDePrueba.entrar(mvc, "pauburitica");
        var ajena = SesionDePrueba.entrar(mvc, "vacaciones");
        long id = crearSolicitud(luis);
        var responsableId = cuentas.loadUserByUsername("pauburitica").id();
        asignar(david, id, responsableId, DOCUMENTOS).andExpect(status().isOk());

        String inicio = "{\"estado\":\"EN_PROCESO\"}";
        String resolucion = "{\"estado\":\"RESUELTA\",\"solucion\":\"Certificado emitido.\"}";
        cambiarEstado(luis, id, inicio).andExpect(status().isForbidden());
        cambiarEstado(ajena, id, inicio).andExpect(status().isNotFound());
        cambiarEstado(paula, id, resolucion).andExpect(status().isConflict());
        comentar(luis, id, "¿Ya está listo?").andExpect(status().isConflict());
        cambiarEstado(paula, id, inicio).andExpect(status().isOk())
                .andExpect(jsonPath("$.puedeComentar").value(true));
        cambiarEstado(paula, id, inicio).andExpect(status().isOk());

        comentar(paula, id, "¿De qué periodo necesitas el certificado?").andExpect(status().isNoContent());
        comentar(luis, id, "Del año 2026.").andExpect(status().isNoContent());
        comentar(david, id, "Comentario de coordinación").andExpect(status().isForbidden());
        comentar(ajena, id, "Comentario ajeno").andExpect(status().isNotFound());
        comentar(luis, id, "  ").andExpect(status().isBadRequest());
        cambiarEstado(paula, id, "{\"estado\":\"RESUELTA\"}").andExpect(status().isBadRequest());
        cambiarEstado(paula, id, resolucion).andExpect(status().isOk())
                .andExpect(jsonPath("$.puedeComentar").value(false));
        cambiarEstado(paula, id, resolucion).andExpect(status().isOk());
        cambiarEstado(paula, id, "{\"estado\":\"RESUELTA\",\"solucion\":\"Otra solución.\"}")
                .andExpect(status().isConflict());
        comentar(luis, id, "Gracias").andExpect(status().isConflict());

        mvc.perform(luis.aplicar(get(BASE + "/{id}", id))).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RESUELTA"))
                .andExpect(jsonPath("$.esSolicitante").value(true));
        for (var sesion : java.util.List.of(luis, david, paula)) {
            mvc.perform(sesion.aplicar(get(BASE + "/{id}/historial", id))).andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(5))
                    .andExpect(jsonPath("$[0].tipo").value("ASIGNACION"))
                    .andExpect(jsonPath("$[1].estadoNuevo").value("EN_PROCESO"))
                    .andExpect(jsonPath("$[2].autor").value("Paula Buriticá"))
                    .andExpect(jsonPath("$[3].autor").value("Luis Martínez"))
                    .andExpect(jsonPath("$[4].mensaje").value("Certificado emitido."));
        }
        mvc.perform(ajena.aplicar(get(BASE + "/{id}/historial", id))).andExpect(status().isNotFound());
    }

    private ResultActions cambiarEstado(SesionDePrueba sesion, long id, String json) throws Exception {
        return mvc.perform(sesion.aplicar(patch(BASE + "/{id}/estado", id))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions comentar(SesionDePrueba sesion, long id, String mensaje) throws Exception {
        return mvc.perform(sesion.aplicar(post(BASE + "/{id}/comentarios", id))
                .contentType(MediaType.APPLICATION_JSON).content("{\"mensaje\":\"%s\"}".formatted(mensaje)));
    }

    @Test
    void luisReabreConfirmaEIsabelRetomaConHistorial() throws Exception {
        crearCuenta("luimartinezra", "Luis Martínez", Set.of(), null);
        crearCuenta("isabelvega", "Isabel Vega", Set.of(Rol.RESPONSABLE), DOCUMENTOS);
        var luis = SesionDePrueba.entrar(mvc, "luimartinezra");
        var isabel = SesionDePrueba.entrar(mvc, "isabelvega");
        var david = SesionDePrueba.entrar(mvc, "coordinacion");
        var ajena = SesionDePrueba.entrar(mvc, "vacaciones");
        long id = crearSolicitud(luis);
        Long responsable = cuentas.loadUserByUsername("isabelvega").id();
        asignar(david, id, responsable, DOCUMENTOS).andExpect(status().isOk());

        String iniciar = "{\"estado\":\"EN_PROCESO\"}";
        String cerrarPrimera = "{\"estado\":\"CERRADA\",\"revisionResolucion\":1}";
        String reabrir = """
                {"estado":"REABIERTA","revisionResolucion":1,"motivo":"El error reapareció al iniciar sesión."}
                """;
        decidir(luis, id, cerrarPrimera).andExpect(status().isConflict());
        cambiarEstado(isabel, id, iniciar).andExpect(status().isOk());
        cambiarEstado(isabel, id, "{\"estado\":\"RESUELTA\",\"solucion\":\"Primera solución.\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.revisionResolucion").value(1));
        cambiarEstado(isabel, id, "{\"estado\":\"CERRADA\"}").andExpect(status().isForbidden());
        decidir(isabel, id, cerrarPrimera).andExpect(status().isForbidden());
        decidir(david, id, cerrarPrimera).andExpect(status().isForbidden());
        decidir(ajena, id, cerrarPrimera).andExpect(status().isNotFound());
        decidir(luis, id, "{\"estado\":\"REABIERTA\",\"revisionResolucion\":1,\"motivo\":\"  \"}")
                .andExpect(status().isBadRequest());
        decidir(luis, id, reabrir).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("REABIERTA"))
                .andExpect(jsonPath("$.responsable.id").value(responsable.toString()));
        decidir(luis, id, reabrir).andExpect(status().isConflict());

        mvc.perform(isabel.aplicar(get(BASE)).param("ambito", "ASIGNADAS").param("estado", "REABIERTA"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0].id").value(id))
                .andExpect(jsonPath("$.contenido[0].puedeCambiarEstado").value(true));
        mvc.perform(david.aplicar(get(BASE + "/{id}/responsables", crearSolicitud(luis))).param("categoria", DOCUMENTOS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.usuario == 'isabelvega')].solicitudesActivas")
                        .value(org.hamcrest.Matchers.contains(1)));
        cambiarEstado(ajena, id, iniciar).andExpect(status().isNotFound());
        cambiarEstado(isabel, id, iniciar).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_PROCESO"));
        cambiarEstado(isabel, id, "{\"estado\":\"RESUELTA\",\"solucion\":\"Nueva solución.\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.revisionResolucion").value(2));
        decidir(luis, id, cerrarPrimera).andExpect(status().isConflict());
        decidir(luis, id, "{\"estado\":\"CERRADA\",\"revisionResolucion\":2}").andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CERRADA"))
                .andExpect(jsonPath("$.puedeEditar").value(false));
        decidir(luis, id, reabrir).andExpect(status().isConflict());
        cambiarEstado(isabel, id, iniciar).andExpect(status().isConflict());

        mvc.perform(luis.aplicar(get(BASE + "/{id}/historial", id))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(7))
                .andExpect(jsonPath("$[2].mensaje").value("Primera solución."))
                .andExpect(jsonPath("$[3].autor").value("Luis Martínez"))
                .andExpect(jsonPath("$[3].mensaje").value("El error reapareció al iniciar sesión."))
                .andExpect(jsonPath("$[4].autor").value("Isabel Vega"))
                .andExpect(jsonPath("$[4].estadoAnterior").value("REABIERTA"))
                .andExpect(jsonPath("$[5].mensaje").value("Nueva solución."))
                .andExpect(jsonPath("$[6].estadoNuevo").value("CERRADA"));
    }

    private ResultActions decidir(SesionDePrueba sesion, long id, String json) throws Exception {
        return mvc.perform(sesion.aplicar(post(BASE + "/{id}/decision", id))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void confirmaCategoriaResponsableEHistorialYActualizaLasBandejas() throws Exception {
        var solicitante = SesionDePrueba.entrar(mvc, "solicitante");
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        var responsable = SesionDePrueba.entrar(mvc, "pauburitica");
        long id = crearSolicitud(solicitante);
        Long paula = cuentas.loadUserByUsername("pauburitica").id();
        Long autor = cuentas.loadUserByUsername("coordinacion").id();

        mvc.perform(coordinacion.aplicar(get(BASE + "/{id}/responsables", id)).param("categoria", DOCUMENTOS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(paula.toString()));

        mvc.perform(coordinacion.aplicar(get(BASE)).param("ambito", "PENDIENTES_ASIGNACION"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].id").value(id));

        asignar(coordinacion, id, paula, DOCUMENTOS)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ASIGNADA"))
                .andExpect(jsonPath("$.categoria.codigo").value(DOCUMENTOS))
                .andExpect(jsonPath("$.responsable.nombre").value("Paula Buriticá"));

        mvc.perform(solicitante.aplicar(get(BASE + "/{id}", id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responsable.id").value(paula.toString()));
        mvc.perform(responsable.aplicar(get(BASE)).param("ambito", "ASIGNADAS").param("estado", "ASIGNADA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].id").value(id));
        mvc.perform(coordinacion.aplicar(get(BASE)).param("ambito", "PENDIENTES_ASIGNACION"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido").isEmpty());

        asignar(coordinacion, id, paula, DOCUMENTOS).andExpect(status().isConflict());
        assertEquals(1L, jdbc.queryForObject("""
                select count(*) from asignaciones_solicitud
                where solicitud_id = ? and autor_id = ? and responsable_id = ?
                  and categoria_anterior = 'OTROS' and categoria_asignada = ? and fecha is not null
                """, Long.class, id, autor, paula, DOCUMENTOS));
    }

    @Test
    void losAccesosDeCoordinacionCoincidenConElListadoFiltrado() throws Exception {
        var solicitante = SesionDePrueba.entrar(mvc, "solicitante");
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        var responsable = SesionDePrueba.entrar(mvc, "pauburitica");
        Long paula = cuentas.loadUserByUsername("pauburitica").id();
        long pendiente = crearSolicitud(solicitante);
        long reasignacion = crearSolicitud(solicitante);
        long resuelta = crearSolicitud(solicitante);
        asignar(coordinacion, reasignacion, paula, DOCUMENTOS).andExpect(status().isOk());
        asignar(coordinacion, resuelta, paula, DOCUMENTOS).andExpect(status().isOk());
        pedirReasignacion(responsable, reasignacion, "Requiere otra persona del área.")
                .andExpect(status().isOk());
        cambiarEstado(responsable, resuelta, "{\"estado\":\"EN_PROCESO\"}").andExpect(status().isOk());
        cambiarEstado(responsable, resuelta, "{\"estado\":\"RESUELTA\",\"solucion\":\"Documento entregado.\"}")
                .andExpect(status().isOk());
        solicitudes.flush();

        mvc.perform(coordinacion.aplicar(get(BASE + "/bandeja-coordinacion")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pendientes.porAsignar").value(1))
                .andExpect(jsonPath("$.pendientes.reasignaciones").value(1))
                .andExpect(jsonPath("$.pendientes.porConfirmar").value(1))
                .andExpect(jsonPath("$.responsables[0].id").value(paula.toString()));
        mvc.perform(coordinacion.aplicar(get(BASE)).param("ambito", "TODAS")
                        .param("estado", "PENDIENTE").param("responsable", "SIN_RESPONSABLE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.contenido[0].id").value(pendiente));
        mvc.perform(coordinacion.aplicar(get(BASE)).param("ambito", "TODAS")
                        .param("reasignacionPendiente", "true").param("responsable", paula.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.contenido[0].id").value(reasignacion));
        mvc.perform(coordinacion.aplicar(get(BASE)).param("ambito", "TODAS").param("estado", "RESUELTA"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.contenido[0].id").value(resuelta));
    }

    @Test
    void rechazaRolesYCandidatosNoElegiblesSinCambiarLaSolicitud() throws Exception {
        var solicitante = SesionDePrueba.entrar(mvc, "solicitante");
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        long id = crearSolicitud(solicitante);
        Long solicitanteId = cuentas.loadUserByUsername("solicitante").id();
        Long paula = cuentas.loadUserByUsername("pauburitica").id();
        Long vacaciones = cuentas.loadUserByUsername("vacaciones").id();

        mvc.perform(solicitante.aplicar(get(BASE + "/{id}/responsables", id)).param("categoria", DOCUMENTOS))
                .andExpect(status().isForbidden());
        mvc.perform(solicitante.aplicar(get(BASE)).param("ambito", "PENDIENTES_ASIGNACION"))
                .andExpect(status().isForbidden());
        asignar(solicitante, id, paula, DOCUMENTOS).andExpect(status().isForbidden());
        asignar(coordinacion, id, solicitanteId, DOCUMENTOS).andExpect(status().isConflict());
        asignar(coordinacion, id, vacaciones, DOCUMENTOS).andExpect(status().isConflict());
        cuentas.actualizarRoles("pauburitica", Set.of());
        mvc.perform(coordinacion.aplicar(get(BASE + "/{id}/responsables", id)).param("categoria", DOCUMENTOS))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        asignar(coordinacion, id, paula, DOCUMENTOS).andExpect(status().isConflict());

        mvc.perform(solicitante.aplicar(get(BASE + "/{id}", id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.categoria.codigo").value("OTROS"))
                .andExpect(jsonPath("$.responsable").value(org.hamcrest.Matchers.nullValue()));
        assertEquals(0L, jdbc.queryForObject("select count(*) from asignaciones_solicitud where solicitud_id = ?", Long.class, id));
    }

    @Test
    void conservaEstadoEHistorialAlReasignarYValidaDisponibilidadAlConfirmar() throws Exception {
        crearCuenta("isabelvega", "Isabel Vega", Set.of(Rol.RESPONSABLE), DOCUMENTOS);
        crearCuenta("luimartinezra", "Luis Martínez", Set.of(), null);
        var luis = SesionDePrueba.entrar(mvc, "luimartinezra");
        var isabel = SesionDePrueba.entrar(mvc, "isabelvega");
        var paula = SesionDePrueba.entrar(mvc, "pauburitica");
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        Long idIsabel = cuentas.loadUserByUsername("isabelvega").id();
        Long idPaula = cuentas.loadUserByUsername("pauburitica").id();
        long caso = crearSolicitud(luis);
        long otroCaso = crearSolicitud(luis);
        asignar(coordinacion, caso, idIsabel, DOCUMENTOS).andExpect(status().isOk());
        cambiarEstado(isabel, caso, "{\"estado\":\"EN_PROCESO\"}").andExpect(status().isOk());

        String disponibilidad = "/api/sesion/perfil/disponibilidad";
        mvc.perform(luis.aplicar(get(disponibilidad))).andExpect(status().isForbidden());
        mvc.perform(isabel.aplicar(get(disponibilidad))).andExpect(status().isOk())
                .andExpect(jsonPath("$.disponible").value(true));
        cambiarDisponibilidad(isabel, false).andExpect(status().isOk())
                .andExpect(jsonPath("$.disponible").value(false));
        mvc.perform(coordinacion.aplicar(get(BASE + "/{id}/responsables", otroCaso)).param("categoria", DOCUMENTOS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.usuario == 'isabelvega')]").isEmpty());
        asignar(coordinacion, otroCaso, idIsabel, DOCUMENTOS).andExpect(status().isConflict());

        pedirReasignacion(luis, caso, "No puedo atenderlo.").andExpect(status().isForbidden());
        pedirReasignacion(paula, caso, "No puedo atenderlo.").andExpect(status().isNotFound());
        pedirReasignacion(isabel, caso, " ").andExpect(status().isBadRequest());
        var respuesta = pedirReasignacion(isabel, caso, "Requiere otro turno.").andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("EN_PROCESO"))
                .andReturn().getResponse().getContentAsString();
        long peticion = ((Number) JsonPath.read(respuesta, "$.reasignacionPendienteId")).longValue();
        pedirReasignacion(isabel, caso, "Duplicada.").andExpect(status().isConflict());
        mvc.perform(coordinacion.aplicar(get(BASE + "/{id}/responsables", caso))
                        .param("categoria", DOCUMENTOS).param("reasignacionId", Long.toString(peticion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.usuario == 'pauburitica')].solicitudesActivas")
                        .value(org.hamcrest.Matchers.contains(0)));

        cambiarDisponibilidad(paula, false).andExpect(status().isOk());
        reasignar(coordinacion, caso, idPaula, peticion).andExpect(status().isConflict());
        cambiarDisponibilidad(paula, true).andExpect(status().isOk());
        reasignar(coordinacion, caso, idPaula, peticion).andExpect(status().isOk())
                .andExpect(jsonPath("$.responsable.nombre").value("Paula Buriticá"))
                .andExpect(jsonPath("$.estado").value("EN_PROCESO"))
                .andExpect(jsonPath("$.reasignacionPendienteId").isEmpty());
        reasignar(coordinacion, caso, idIsabel, peticion).andExpect(status().isConflict());
        mvc.perform(isabel.aplicar(get(BASE + "/{id}", caso))).andExpect(status().isNotFound());
        comentar(paula, caso, "Continúo el caso.").andExpect(status().isNoContent());
        mvc.perform(luis.aplicar(get(BASE + "/{id}/historial", caso))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[2].tipo").value("PETICION_REASIGNACION"))
                .andExpect(jsonPath("$[2].mensaje").value("Requiere otro turno."))
                .andExpect(jsonPath("$[3].tipo").value("REASIGNACION"))
                .andExpect(jsonPath("$[3].responsableAnterior").value("Isabel Vega"))
                .andExpect(jsonPath("$[3].responsable").value("Paula Buriticá"));
    }

    @Test
    void resolverElCasoDejaSinEfectoLaPeticionPendiente() throws Exception {
        var solicitante = SesionDePrueba.entrar(mvc, "solicitante");
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        var paula = SesionDePrueba.entrar(mvc, "pauburitica");
        long caso = crearSolicitud(solicitante);
        asignar(coordinacion, caso, cuentas.loadUserByUsername("pauburitica").id(), DOCUMENTOS)
                .andExpect(status().isOk());
        cambiarEstado(paula, caso, "{\"estado\":\"EN_PROCESO\"}").andExpect(status().isOk());
        pedirReasignacion(paula, caso, "Solicito apoyo.").andExpect(status().isOk());
        cambiarEstado(paula, caso, "{\"estado\":\"RESUELTA\",\"solucion\":\"Se emitió la constancia.\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.reasignacionPendienteId").isEmpty());
        mvc.perform(solicitante.aplicar(get(BASE + "/{id}/historial", caso))).andExpect(status().isOk())
                .andExpect(jsonPath("$[3].tipo").value("REASIGNACION_CANCELADA"))
                .andExpect(jsonPath("$[4].estadoNuevo").value("RESUELTA"));
    }

    private ResultActions cambiarDisponibilidad(SesionDePrueba sesion, boolean disponible) throws Exception {
        return mvc.perform(sesion.aplicar(patch("/api/sesion/perfil/disponibilidad"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"disponible\":%s}".formatted(disponible)));
    }

    private ResultActions pedirReasignacion(SesionDePrueba sesion, long id, String motivo) throws Exception {
        return mvc.perform(sesion.aplicar(post(BASE + "/{id}/pedir-reasignacion", id))
                .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"%s\"}".formatted(motivo)));
    }

    private ResultActions reasignar(SesionDePrueba sesion, long id, Long responsable, long peticion) throws Exception {
        return mvc.perform(sesion.aplicar(post(BASE + "/{id}/asignacion", id)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"categoria\":\"%s\",\"responsableId\":%s,\"reasignacionId\":%s}"
                        .formatted(DOCUMENTOS, responsable, peticion)));
    }

    @Test
    void limitaLasAsignacionesYLiberaElCupoAlResolverInclusoSiSeReabreSobreElLimite() throws Exception {
        var solicitante = SesionDePrueba.entrar(mvc, "solicitante");
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        var paula = SesionDePrueba.entrar(mvc, "pauburitica");
        long caso = crearSolicitud(solicitante);
        long nueva = crearSolicitud(solicitante);
        Long responsable = cuentas.loadUserByUsername("pauburitica").id();
        asignar(coordinacion, caso, responsable, DOCUMENTOS).andExpect(status().isOk());
        asignar(coordinacion, crearSolicitud(solicitante), responsable, DOCUMENTOS).andExpect(status().isOk());
        asignar(coordinacion, crearSolicitud(solicitante), responsable, DOCUMENTOS).andExpect(status().isOk());
        asignar(coordinacion, nueva, responsable, DOCUMENTOS).andExpect(status().isConflict());
        mvc.perform(coordinacion.aplicar(get(BASE + "/{id}/responsables", nueva)).param("categoria", DOCUMENTOS))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());

        cambiarEstado(paula, caso, "{\"estado\":\"EN_PROCESO\"}").andExpect(status().isOk());
        cambiarEstado(paula, caso, "{\"estado\":\"RESUELTA\",\"solucion\":\"Se emitió la constancia.\"}")
                .andExpect(status().isOk());

        mvc.perform(coordinacion.aplicar(get(BASE + "/{id}/responsables", nueva)).param("categoria", DOCUMENTOS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].usuario").value("pauburitica"))
                .andExpect(jsonPath("$[0].solicitudesActivas").value(2))
                .andExpect(jsonPath("$[0].limite").value(3));
        asignar(coordinacion, nueva, responsable, DOCUMENTOS).andExpect(status().isOk());
        decidir(solicitante, caso, "{\"estado\":\"REABIERTA\",\"revisionResolucion\":1,\"motivo\":\"Continúa el error.\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("REABIERTA"));
        comprobarCarga(paula, 4, 3, true);
        long siguiente = crearSolicitud(solicitante);
        asignar(coordinacion, siguiente, responsable, DOCUMENTOS).andExpect(status().isConflict());
    }

    @Test
    void otraPersonaDeCoordinacionApruebaLaReduccionYSeRestauraElLimiteAlResolver() throws Exception {
        cuentas.actualizarRoles("pauburitica", Set.of(Rol.RESPONSABLE, Rol.COORDINADOR));
        var solicitante = SesionDePrueba.entrar(mvc, "solicitante");
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        var paula = SesionDePrueba.entrar(mvc, "pauburitica");
        long caso = crearSolicitud(solicitante);
        long nueva = crearSolicitud(solicitante);
        var responsableId = cuentas.loadUserByUsername("pauburitica").id();
        asignar(coordinacion, caso, responsableId, DOCUMENTOS).andExpect(status().isOk());
        cambiarEstado(paula, caso, "{\"estado\":\"EN_PROCESO\"}").andExpect(status().isOk());
        String peticion = """
                {"limite":1,"motivo":"Revisión de expedientes completos."}
                """;
        mvc.perform(solicitante.aplicar(post(BASE + "/{id}/reduccion-capacidad", caso))
                .contentType(MediaType.APPLICATION_JSON).content(peticion)).andExpect(status().isForbidden());
        String cuerpo = mvc.perform(paula.aplicar(post(BASE + "/{id}/reduccion-capacidad", caso))
                .contentType(MediaType.APPLICATION_JSON).content(peticion))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reduccionCapacidad.aprobada").value(false))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(cuerpo, "$.reduccionCapacidad.id")).longValue();
        String aprobar = "{\"reduccionId\":%d,\"aprobada\":true}".formatted(id);
        comprobarCarga(paula, 1, 3, false);
        mvc.perform(paula.aplicar(post(BASE + "/{id}/reduccion-capacidad/decision", caso))
                .contentType(MediaType.APPLICATION_JSON).content(aprobar)).andExpect(status().isForbidden());
        mvc.perform(coordinacion.aplicar(post(BASE + "/{id}/reduccion-capacidad/decision", caso))
                .contentType(MediaType.APPLICATION_JSON).content(aprobar))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reduccionCapacidad.aprobada").value(true));
        comprobarCarga(paula, 1, 1, true);
        asignar(coordinacion, nueva, responsableId, DOCUMENTOS).andExpect(status().isConflict());
        cambiarEstado(paula, caso, "{\"estado\":\"RESUELTA\",\"solucion\":\"Revisión completa.\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.reduccionCapacidad").isEmpty());
        comprobarCarga(paula, 0, 3, false);
        mvc.perform(solicitante.aplicar(get(BASE + "/{id}/historial", caso))).andExpect(status().isOk())
                .andExpect(jsonPath("$[2].tipo").value("PETICION_CAPACIDAD"))
                .andExpect(jsonPath("$[3].tipo").value("CAPACIDAD_APROBADA"))
                .andExpect(jsonPath("$[4].tipo").value("CAPACIDAD_FINALIZADA"));
    }

    private void comprobarCarga(SesionDePrueba sesion, int activas, int limite, boolean ocupada) throws Exception {
        mvc.perform(sesion.aplicar(get("/api/sesion/perfil/disponibilidad"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.solicitudesActivas").value(activas))
                .andExpect(jsonPath("$.limite").value(limite))
                .andExpect(jsonPath("$.ocupada").value(ocupada));
    }

    @Test
    void cancelaDuplicadaConHistorialVisibleSegunPermisosYLiberaLaCarga() throws Exception {
        var solicitante = SesionDePrueba.entrar(mvc, "solicitante");
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        var paula = SesionDePrueba.entrar(mvc, "pauburitica");
        long original = crearSolicitud(solicitante);
        long duplicada = crearSolicitud(solicitante);
        long idPaula = cuentas.loadUserByUsername("pauburitica").id();
        asignar(coordinacion, duplicada, idPaula, DOCUMENTOS).andExpect(status().isOk());
        cambiarEstado(paula, duplicada, "{\"estado\":\"EN_PROCESO\"}").andExpect(status().isOk());
        pedirReasignacion(paula, duplicada, "Requiere otro turno.").andExpect(status().isOk());
        String peticion = mvc.perform(paula.aplicar(post(BASE + "/{id}/reduccion-capacidad", duplicada))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"limite\":1,\"motivo\":\"Caso extenso.\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long reduccion = ((Number) JsonPath.read(peticion, "$.reduccionCapacidad.id")).longValue();
        mvc.perform(coordinacion.aplicar(post(BASE + "/{id}/reduccion-capacidad/decision", duplicada))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reduccionId\":%d,\"aprobada\":true}".formatted(reduccion)))
                .andExpect(status().isOk());
        comprobarCarga(paula, 1, 1, true);

        String datos = "{\"motivo\":\"DUPLICADA\",\"justificacion\":\"La misma constancia ya fue solicitada.\","
                + "\"solicitudOriginalId\":\"%d\"}".formatted(original);
        cancelar(paula, duplicada, datos).andExpect(status().isForbidden());
        cambiarEstado(paula, duplicada, "{\"estado\":\"CANCELADA\"}").andExpect(status().isForbidden());
        cancelar(coordinacion, duplicada, datos).andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("CANCELADA"))
                .andExpect(jsonPath("$.reasignacionPendienteId").isEmpty())
                .andExpect(jsonPath("$.reduccionCapacidad").isEmpty());
        comprobarCarga(paula, 0, 3, false);

        String evento = "$[?(@.tipo == 'CANCELACION')]";
        for (var lector : java.util.List.of(solicitante, coordinacion)) {
            mvc.perform(lector.aplicar(get(BASE + "/{id}/historial", duplicada)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath(evento + ".solicitudOriginalId").value(org.hamcrest.Matchers.contains(Long.toString(original))))
                    .andExpect(jsonPath(evento + ".estadoAnterior").value(org.hamcrest.Matchers.contains("EN_PROCESO")))
                    .andExpect(jsonPath(evento + ".estadoNuevo").value(org.hamcrest.Matchers.contains("CANCELADA")))
                    .andExpect(jsonPath(evento + ".autor").value(org.hamcrest.Matchers.contains("Coordinación")))
                    .andExpect(jsonPath(evento + ".motivoCancelacion").value(org.hamcrest.Matchers.contains("DUPLICADA")))
                    .andExpect(jsonPath(evento + ".mensaje").value(org.hamcrest.Matchers.contains("La misma constancia ya fue solicitada.")))
                    .andExpect(jsonPath(evento + ".fecha").value(org.hamcrest.Matchers.hasSize(1)))
                    .andExpect(jsonPath("$[?(@.tipo == 'REASIGNACION_CANCELADA')]").value(org.hamcrest.Matchers.hasSize(1)))
                    .andExpect(jsonPath("$[?(@.tipo == 'CAPACIDAD_FINALIZADA')]").value(org.hamcrest.Matchers.hasSize(1)));
        }
        mvc.perform(paula.aplicar(get(BASE + "/{id}/historial", duplicada)))
                .andExpect(status().isOk())
                .andExpect(jsonPath(evento + ".solicitudOriginalId")
                        .value(org.hamcrest.Matchers.contains(org.hamcrest.Matchers.nullValue())));
        mvc.perform(solicitante.aplicar(get(BASE + "/{id}", duplicada)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.puedeEditar").value(false));
        mvc.perform(solicitante.aplicar(get(BASE + "/{id}", original)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("PENDIENTE"));
        mvc.perform(coordinacion.aplicar(get(BASE)).param("ambito", "TODAS").param("estado", "CANCELADA"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1));
        cancelar(coordinacion, original, RETIRO).andExpect(status().isConflict());
        cancelar(coordinacion, duplicada, datos).andExpect(status().isConflict());
        cambiarEstado(paula, duplicada, "{\"estado\":\"EN_PROCESO\"}").andExpect(status().isConflict());
    }

    @Test
    void validaMotivoJustificacionOriginalYEstadosDeCancelacion() throws Exception {
        var solicitante = SesionDePrueba.entrar(mvc, "solicitante");
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        var otraPersona = SesionDePrueba.entrar(mvc, "vacaciones");
        var paula = SesionDePrueba.entrar(mvc, "pauburitica");
        long caso = crearSolicitud(solicitante);
        long ajena = crearSolicitud(otraPersona);
        long cancelada = crearSolicitud(solicitante);
        cancelar(coordinacion, cancelada, RETIRO).andExpect(status().isOk());

        cancelar(solicitante, caso, RETIRO).andExpect(status().isForbidden());
        cancelar(coordinacion, caso, "{\"justificacion\":\"Retiro por correo\"}").andExpect(status().isBadRequest());
        cancelar(coordinacion, caso, "{\"motivo\":\"REGISTRO_ERRONEO\",\"justificacion\":\"  \"}")
                .andExpect(status().isBadRequest());
        cancelar(coordinacion, caso, "{\"motivo\":\"DUPLICADA\",\"justificacion\":\"Mismo caso\"}")
                .andExpect(status().isBadRequest());
        String duplicada = "{\"motivo\":\"DUPLICADA\",\"justificacion\":\"Mismo caso\",\"solicitudOriginalId\":%d}";
        cancelar(coordinacion, caso, duplicada.formatted(ajena)).andExpect(status().isConflict());
        cancelar(coordinacion, caso, duplicada.formatted(caso)).andExpect(status().isConflict());
        cancelar(coordinacion, caso, duplicada.formatted(cancelada)).andExpect(status().isConflict());
        cancelar(coordinacion, caso, duplicada.formatted(Long.MAX_VALUE)).andExpect(status().isNotFound());

        asignar(coordinacion, caso, cuentas.loadUserByUsername("pauburitica").id(), DOCUMENTOS).andExpect(status().isOk());
        cambiarEstado(paula, caso, "{\"estado\":\"EN_PROCESO\"}").andExpect(status().isOk());
        cambiarEstado(paula, caso, "{\"estado\":\"RESUELTA\",\"solucion\":\"Revisión completa.\"}").andExpect(status().isOk());
        cancelar(coordinacion, caso, RETIRO).andExpect(status().isConflict());
        decidir(solicitante, caso, "{\"estado\":\"REABIERTA\",\"revisionResolucion\":1,\"motivo\":\"Continúa el error.\"}")
                .andExpect(status().isOk());
        cancelar(coordinacion, caso, RETIRO).andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("CANCELADA"));
    }

    private static final String RETIRO = "{\"motivo\":\"RETIRO_SOLICITADO\",\"justificacion\":\"Solicitó el retiro por correo el 12 de junio.\"}";

    private ResultActions cancelar(SesionDePrueba sesion, long id, String datos) throws Exception {
        return mvc.perform(sesion.aplicar(post(BASE + "/{id}/cancelacion", id))
                .contentType(MediaType.APPLICATION_JSON).content(datos));
    }

    @Test
    void recomiendaLaMenorCargaYOrdenaPorNombreEnEmpates() throws Exception {
        crearCuenta("zulema", "Zulema", Set.of(Rol.RESPONSABLE), DOCUMENTOS);
        crearCuenta("alicia", "Alicia", Set.of(Rol.RESPONSABLE), DOCUMENTOS);
        var solicitante = SesionDePrueba.entrar(mvc, "solicitante");
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        Long paula = cuentas.loadUserByUsername("pauburitica").id();
        Long alicia = cuentas.loadUserByUsername("alicia").id();
        Long zulema = cuentas.loadUserByUsername("zulema").id();
        long pendiente = crearSolicitud(solicitante);
        asignar(coordinacion, crearSolicitud(solicitante), paula, DOCUMENTOS).andExpect(status().isOk());
        jdbc.update("update solicitudes set responsable_id = ?, estado = 'CERRADA' where id = ?",
                alicia, crearSolicitud(solicitante));

        mvc.perform(coordinacion.aplicar(get(BASE + "/{id}/responsables", pendiente)).param("categoria", DOCUMENTOS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].usuario").value("alicia"))
                .andExpect(jsonPath("$[0].solicitudesActivas").value(0))
                .andExpect(jsonPath("$[0].recomendado").value(true))
                .andExpect(jsonPath("$[1].usuario").value("zulema"))
                .andExpect(jsonPath("$[1].recomendado").value(false))
                .andExpect(jsonPath("$[2].usuario").value("pauburitica"))
                .andExpect(jsonPath("$[2].solicitudesActivas").value(1));

        jdbc.update("update solicitudes set responsable_id = ?, estado = 'EN_PROCESO' where id = ?",
                alicia, crearSolicitud(solicitante));
        jdbc.update("update solicitudes set responsable_id = ?, estado = 'EN_PROCESO' where id = ?",
                zulema, crearSolicitud(solicitante));
        jdbc.update("update solicitudes set responsable_id = ?, estado = 'EN_PROCESO' where id = ?",
                alicia, crearSolicitud(solicitante));
        mvc.perform(coordinacion.aplicar(get(BASE + "/{id}/responsables", pendiente)).param("categoria", DOCUMENTOS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].usuario").value("pauburitica"))
                .andExpect(jsonPath("$[0].solicitudesActivas").value(1))
                .andExpect(jsonPath("$[0].recomendado").value(true))
                .andExpect(jsonPath("$[1].usuario").value("zulema"))
                .andExpect(jsonPath("$[2].usuario").value("alicia"))
                .andExpect(jsonPath("$[2].solicitudesActivas").value(2));
    }

    @Test
    void soloCoordinacionCambiaLaPrioridadYDejaConstanciaDelMotivo() throws Exception {
        var solicitante = SesionDePrueba.entrar(mvc, "solicitante");
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        crearCuenta("administracion", "Administración", Set.of(Rol.ADMINISTRADOR), null);
        var administracion = SesionDePrueba.entrar(mvc, "administracion");
        long id = crearSolicitud(solicitante);

        mvc.perform(solicitante.aplicar(get(BASE + "/{id}", id))).andExpect(status().isOk())
                .andExpect(jsonPath("$.prioridad").value("NORMAL"));
        cambiarPrioridad(solicitante, id, "ALTA", "Plazo próximo").andExpect(status().isForbidden());
        cambiarPrioridad(administracion, id, "ALTA", "Plazo próximo").andExpect(status().isForbidden());
        cambiarPrioridad(coordinacion, id, "URGENTE", "Plazo próximo").andExpect(status().isBadRequest());
        cambiarPrioridad(coordinacion, id, "ALTA", "   ").andExpect(status().isBadRequest());
        cambiarPrioridad(coordinacion, id, "ALTA", " Plazo próximo ").andExpect(status().isOk())
                .andExpect(jsonPath("$.prioridad").value("ALTA"));
        cambiarPrioridad(coordinacion, id, "ALTA", "Reintento").andExpect(status().isOk());

        mvc.perform(solicitante.aplicar(get(BASE + "/{id}/historial", id))).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].tipo").value("CAMBIO_PRIORIDAD"))
                .andExpect(jsonPath("$[0].prioridadAnterior").value("NORMAL"))
                .andExpect(jsonPath("$[0].prioridadNueva").value("ALTA"))
                .andExpect(jsonPath("$[0].autor").value("Coordinación"))
                .andExpect(jsonPath("$[0].fecha").isString())
                .andExpect(jsonPath("$[0].mensaje").value("Plazo próximo"));

        cancelar(coordinacion, id, """
                {"motivo":"RETIRO_SOLICITADO","justificacion":"El solicitante pidió retirar el caso"}
                """).andExpect(status().isOk());
        cambiarPrioridad(coordinacion, id, "BAJA", "Caso retirado").andExpect(status().isConflict());
    }

    @Test
    void confirmaLaPrioridadAlAsignarYOrdenaAntesDePaginar() throws Exception {
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        var solicitante = SesionDePrueba.entrar(mvc, "solicitante");
        var paula = SesionDePrueba.entrar(mvc, "pauburitica");
        Long responsable = cuentas.loadUserByUsername("pauburitica").id();
        long primera = crearSolicitud(solicitante);
        long segunda = crearSolicitud(solicitante);
        long tercera = crearSolicitud(solicitante);
        String datos = """
                {"categoria":"%s","responsableId":"%s","cambioPrioridad":{"prioridad":"%s","motivo":"Impacto observado"}}
                """;
        for (long id : new long[] {segunda, primera, tercera}) {
            String prioridad = id == tercera ? "BAJA" : "CRITICA";
            mvc.perform(coordinacion.aplicar(post(BASE + "/{id}/asignacion", id))
                            .contentType(MediaType.APPLICATION_JSON).content(datos.formatted(DOCUMENTOS, responsable, prioridad)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.prioridad").value(prioridad))
                    .andExpect(jsonPath("$.estado").value("ASIGNADA"));
        }
        mvc.perform(paula.aplicar(get(BASE + "/{id}/historial", primera))).andExpect(status().isOk())
                .andExpect(jsonPath("$[1].tipo").value("CAMBIO_PRIORIDAD"));
        cambiarPrioridad(paula, primera, "NORMAL", "Revisión").andExpect(status().isForbidden());

        for (String ambito : new String[] {"PROPIAS", "TODAS", "ASIGNADAS"}) {
            var lector = switch (ambito) {
                case "PROPIAS" -> solicitante;
                case "ASIGNADAS" -> paula;
                default -> coordinacion;
            };
            mvc.perform(lector.aplicar(get(BASE).param("ambito", ambito)
                            .param("prioridad", "CRITICA").param("estado", "ASIGNADA")
                            .param("categoria", DOCUMENTOS)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(2))
                    .andExpect(jsonPath("$.contenido[0].id").value(segunda));
            if (!ambito.equals("PROPIAS")) {
                mvc.perform(lector.aplicar(get(BASE).param("ambito", ambito)
                                .param("prioridadPrimero", "true").param("tamano", "1")))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(3))
                        .andExpect(jsonPath("$.contenido[0].id").value(primera));
            }
        }
    }

    private ResultActions cambiarPrioridad(SesionDePrueba sesion, long id, String prioridad, String motivo) throws Exception {
        return mvc.perform(sesion.aplicar(patch(BASE + "/{id}/prioridad", id)).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"prioridad":"%s","motivo":"%s"}
                        """.formatted(prioridad, motivo)));
    }

    @Test
    void adjuntosValidanContenidoTamanoYCupoYConservanLaActividadAlRetirar() throws Exception {
        var solicitante = SesionDePrueba.entrar(mvc, "solicitante");
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        var id = crearSolicitud(solicitante);
        String ruta = BASE + "/" + id + "/adjuntos";
        byte[] png = imagen("png");
        byte[] jpeg = imagen("jpeg");
        byte[] pdf = pdf();
        subirAdjunto(solicitante, ruta, "falso.pdf", png).andExpect(status().isUnsupportedMediaType());
        subirAdjunto(solicitante, ruta, "falso.png", new byte[] {1, 2, 3}).andExpect(status().isUnsupportedMediaType());
        subirAdjunto(solicitante, ruta, "informe.pdf", "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII))
                .andExpect(status().isUnsupportedMediaType());
        subirAdjunto(solicitante, ruta, "../captura.png", png).andExpect(status().isBadRequest());
        subirAdjunto(solicitante, ruta, "vacio.pdf", new byte[0]).andExpect(status().isBadRequest());
        subirAdjunto(solicitante, ruta, "grande.pdf", new byte[10 * 1024 * 1024 + 1])
                .andExpect(status().is(413));

        subirAdjunto(solicitante, ruta, "Certificación.pdf", pdf).andExpect(status().isCreated());
        subirAdjunto(coordinacion, ruta, "captura.PNG", png).andExpect(status().isCreated());
        subirAdjunto(solicitante, ruta, "foto.JPG", jpeg).andExpect(status().isCreated());
        subirAdjunto(solicitante, ruta, "foto2.jpeg", jpeg).andExpect(status().isCreated());
        subirAdjunto(solicitante, ruta, "certificado.pdf", pdf).andExpect(status().isCreated());
        subirAdjunto(solicitante, ruta, "sexto.png", png).andExpect(status().isConflict());

        String listado = mvc.perform(solicitante.aplicar(get(ruta))).andExpect(status().isOk())
                .andExpect(jsonPath("$.archivos.length()").value(5))
                .andExpect(jsonPath("$.archivos[0].puedeRetirar").value(true))
                .andExpect(jsonPath("$.archivos[1].puedeRetirar").value(false))
                .andReturn().getResponse().getContentAsString();
        long primero = ((Number) JsonPath.read(listado, "$.archivos[0].id")).longValue();
        long segundo = ((Number) JsonPath.read(listado, "$.archivos[1].id")).longValue();
        mvc.perform(solicitante.aplicar(get(ruta + "/" + primero))).andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().bytes(pdf))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment;")));

        retirarAdjunto(solicitante, ruta, segundo, "").andExpect(status().isForbidden());
        retirarAdjunto(coordinacion, ruta, primero, " ").andExpect(status().isBadRequest());
        retirarAdjunto(solicitante, ruta, primero, "").andExpect(status().isNoContent());
        mvc.perform(solicitante.aplicar(get(ruta + "/" + primero))).andExpect(status().isNotFound());
        assertEquals(1, jdbc.queryForObject(
                "SELECT count(*) FROM adjuntos_solicitud WHERE id = ? AND contenido IS NULL", Integer.class, primero));
        subirAdjunto(solicitante, ruta, "reemplazo.png", png).andExpect(status().isCreated());

        mvc.perform(solicitante.aplicar(get(BASE + "/{id}/historial", id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].tipo").value("ADJUNTO_SUBIDO"))
                .andExpect(jsonPath("$[0].adjuntoNombre").value("Certificación.pdf"))
                .andExpect(jsonPath("$[0].autor").value("Solicitante"))
                .andExpect(jsonPath("$[0].fecha").isString())
                .andExpect(jsonPath("$[5].tipo").value("ADJUNTO_RETIRADO"))
                .andExpect(jsonPath("$[5].adjuntoNombre").value("Certificación.pdf"))
                .andExpect(jsonPath("$[5].autor").value("Solicitante"));
    }

    @Test
    void adjuntosSiguenLaAsignacionYCoordinacionPuedeRetirarDespuesDelCierre() throws Exception {
        var solicitante = SesionDePrueba.entrar(mvc, "solicitante");
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        var paula = SesionDePrueba.entrar(mvc, "pauburitica");
        crearCuenta("isabel", "Isabel", Set.of(Rol.RESPONSABLE), DOCUMENTOS);
        var isabel = SesionDePrueba.entrar(mvc, "isabel");
        var id = crearSolicitud(solicitante);
        var ajena = crearSolicitud(solicitante);
        String ruta = BASE + "/" + id + "/adjuntos";
        byte[] png = imagen("png");
        mvc.perform(paula.aplicar(get(ruta))).andExpect(status().isNotFound());
        subirAdjunto(paula, ruta, "captura.png", png).andExpect(status().isNotFound());
        subirAdjunto(solicitante, ruta, "solicitud.png", png).andExpect(status().isCreated());
        asignar(coordinacion, id, cuentas.loadUserByUsername("pauburitica").id(), DOCUMENTOS)
                .andExpect(status().isOk());
        subirAdjunto(paula, ruta, "responsable.png", png).andExpect(status().isCreated());
        String listado = mvc.perform(paula.aplicar(get(ruta))).andExpect(status().isOk())
                .andExpect(jsonPath("$.archivos.length()").value(2))
                .andExpect(jsonPath("$.archivos[1].puedeRetirar").value(false))
                .andReturn().getResponse().getContentAsString();
        long primero = ((Number) JsonPath.read(listado, "$.archivos[0].id")).longValue();
        long segundo = ((Number) JsonPath.read(listado, "$.archivos[1].id")).longValue();
        retirarAdjunto(solicitante, ruta, primero, "").andExpect(status().isForbidden());
        retirarAdjunto(paula, ruta, segundo, "").andExpect(status().isForbidden());
        mvc.perform(paula.aplicar(get(ruta + "/" + segundo))).andExpect(status().isOk());
        mvc.perform(coordinacion.aplicar(get(BASE + "/" + ajena + "/adjuntos/" + segundo)))
                .andExpect(status().isNotFound());

        var peticion = pedirReasignacion(paula, id, "Debe continuar Isabel").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long peticionId = ((Number) JsonPath.read(peticion, "$.reasignacionPendienteId")).longValue();
        reasignar(coordinacion, id, cuentas.loadUserByUsername("isabel").id(), peticionId).andExpect(status().isOk());
        mvc.perform(paula.aplicar(get(ruta + "/" + segundo))).andExpect(status().isNotFound());
        mvc.perform(isabel.aplicar(get(ruta + "/" + segundo))).andExpect(status().isOk());
        cambiarEstado(isabel, id, "{\"estado\":\"EN_PROCESO\"}").andExpect(status().isOk());
        cambiarEstado(isabel, id, "{\"estado\":\"RESUELTA\",\"solucion\":\"Se entregaron los documentos\"}")
                .andExpect(status().isOk());
        decidir(solicitante, id, "{\"estado\":\"CERRADA\",\"revisionResolucion\":1}").andExpect(status().isOk());
        subirAdjunto(coordinacion, ruta, "cierre.png", png).andExpect(status().isConflict());
        mvc.perform(isabel.aplicar(get(ruta + "/" + segundo))).andExpect(status().isOk());
        retirarAdjunto(coordinacion, ruta, segundo, " Archivo subido por error ").andExpect(status().isNoContent());
        mvc.perform(isabel.aplicar(get(ruta + "/" + segundo))).andExpect(status().isNotFound());

        mvc.perform(isabel.aplicar(get(BASE + "/{id}/historial", id))).andExpect(status().isOk())
                .andExpect(jsonPath("$[-1].tipo").value("ADJUNTO_RETIRADO"))
                .andExpect(jsonPath("$[-1].adjuntoNombre").value("responsable.png"))
                .andExpect(jsonPath("$[-1].mensaje").value("Archivo subido por error"))
                .andExpect(jsonPath("$[-1].autor").value("Coordinación"));
    }

    private ResultActions subirAdjunto(SesionDePrueba sesion, String ruta, String nombre, byte[] bytes) throws Exception {
        return mvc.perform(sesion.aplicar(multipart(ruta)
                .file(new MockMultipartFile("archivo", nombre, "application/octet-stream", bytes))));
    }

    private ResultActions retirarAdjunto(SesionDePrueba sesion, String ruta, long id, String motivo) throws Exception {
        return mvc.perform(sesion.aplicar(post(ruta + "/" + id + "/retiro")).contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivo\":\"%s\"}".formatted(motivo)));
    }

    private static byte[] imagen(String formato) throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), formato, bytes);
        return bytes.toByteArray();
    }

    private static byte[] pdf() {
        String encabezado = "%PDF-1.4\n";
        String catalogo = "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n";
        String paginas = "2 0 obj\n<< /Type /Pages /Kids [] /Count 0 >>\nendobj\n";
        String cuerpo = encabezado + catalogo + paginas;
        String referencias = """
                xref
                0 3
                0000000000 65535 f
                %010d 00000 n
                %010d 00000 n
                trailer
                << /Root 1 0 R /Size 3 >>
                startxref
                %d
                %%%%EOF
                """.formatted(encabezado.length(), encabezado.length() + catalogo.length(), cuerpo.length());
        return (cuerpo + referencias).getBytes(StandardCharsets.US_ASCII);
    }

    private long crearSolicitud(SesionDePrueba sesion) throws Exception {
        var respuesta = mvc.perform(sesion.aplicar(post(BASE)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Constancia\",\"descripcion\":\"Solicitud de prueba.\",\"categoria\":\"OTROS\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(respuesta, "$.id")).longValue();
    }

    private ResultActions asignar(SesionDePrueba sesion, long id, Long responsable, String categoria) throws Exception {
        return mvc.perform(sesion.aplicar(post(BASE + "/{id}/asignacion", id)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"categoria\":\"%s\",\"responsableId\":\"%s\"}".formatted(categoria, responsable)));
    }

    private void crearCuenta(String usuario, String nombre, Set<Rol> roles, String especialidad) {
        cuentas.crear(usuario + "@empresaficticia.com", nombre, CLAVE);
        cuentas.actualizarRoles(usuario, roles);
        if (especialidad != null) {
            cuentas.actualizarEspecialidades(usuario, Set.of(especialidad));
        }
    }
}
