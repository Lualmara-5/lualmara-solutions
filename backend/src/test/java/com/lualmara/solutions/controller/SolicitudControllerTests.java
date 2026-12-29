package com.lualmara.solutions.controller;

import com.jayway.jsonpath.JsonPath;
import com.lualmara.solutions.identidad.Cuentas;
import com.lualmara.solutions.identidad.Rol;
import com.lualmara.solutions.model.CategoriaSolicitud;
import com.lualmara.solutions.model.EstadoSolicitud;
import com.lualmara.solutions.model.Solicitud;
import com.lualmara.solutions.repository.SolicitudRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SolicitudControllerTests {

    private static final String RUTA = "/api/solicitudes";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SolicitudRepository repositorio;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private Cuentas cuentas;

    @Autowired
    private JdbcTemplate jdbc;

    private SesionDePrueba sesion;

    @BeforeEach
    void iniciarSesion() throws Exception {
        cuentas.crear("consultas@empresaficticia.com", "Pruebas de consultas", SesionDePrueba.CLAVE);
        cuentas.actualizarRoles("consultas", java.util.Set.of(Rol.COORDINADOR, Rol.RESPONSABLE));
        sesion = SesionDePrueba.entrar(mockMvc, "consultas");
    }

    @Test
    void elBuscadorPriorizaTitulosNormalizadosYPaginaAntesDeMostrarResultados() throws Exception {
        var antiguo = repositorio.saveAndFlush(new Solicitud("Conexión de red", "Detalle sin la coincidencia."));
        repositorio.saveAndFlush(new Solicitud("Enrutador", "Falla en la conexio\u0301n de red."));
        var reciente = repositorio.saveAndFlush(new Solicitud("Revisar CONEXIÓN", "También menciona la conexión."));
        String ruta = RUTA + "/busqueda";

        enviar(get(ruta).param("q", "  cOnExIoN  ").param("tamano", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(3))
                .andExpect(jsonPath("$.totalPaginas").value(3))
                .andExpect(jsonPath("$.contenido[0].id").value(reciente.getId()))
                .andExpect(jsonPath("$.contenido[0].estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.contenido[0].prioridad").value("NORMAL"))
                .andExpect(jsonPath("$.contenido[0].descripcion").doesNotHaveJsonPath());
        enviar(get(ruta).param("q", "conexion").param("tamano", "1").param("pagina", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0].id").value(antiguo.getId()));
        enviar(get(ruta).param("q", "conexion").param("tamano", "1").param("pagina", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0].titulo").value("Enrutador"));

        repositorio.saveAndFlush(new Solicitud("Referencia " + reciente.getId(), "Contiene el número como texto."));
        for (String consulta : new String[] {"#" + reciente.getId(), reciente.getId().toString()}) {
            enviar(get(ruta).param("q", consulta)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalElementos").value(1))
                    .andExpect(jsonPath("$.contenido[0].id").value(reciente.getId()));
        }
        enviar(get(ruta).param("q", "9999999999999999999999")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(0));
        enviar(get(ruta).param("q", " ")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
        enviar(get(ruta).param("q", "%")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
        enviar(get(ruta).param("q", "x".repeat(201))).andExpect(status().isBadRequest());
    }

    @Test
    void elBuscadorFiltraYCuentaSegunLosRolesYLaAsignacionVigente() throws Exception {
        var roles = java.util.Set.of(Rol.RESPONSABLE);
        cuentas.crear("doble@empresaficticia.com", "Cuenta con dos roles", SesionDePrueba.CLAVE);
        cuentas.actualizarRoles("doble", roles);
        cuentas.crear("administracion@empresaficticia.com", "Administración", SesionDePrueba.CLAVE);
        cuentas.actualizarRoles("administracion", java.util.Set.of(Rol.ADMINISTRADOR));
        var doble = SesionDePrueba.entrar(mockMvc, "doble");
        var administracion = SesionDePrueba.entrar(mockMvc, "administracion");
        Long dobleId = cuentas.loadUserByUsername("doble").id();
        Long administracionId = cuentas.loadUserByUsername("administracion").id();
        CategoriaSolicitud categoria = entityManager.getReference(CategoriaSolicitud.class, "OTROS");

        var propia = repositorio.saveAndFlush(new Solicitud("Certificado propio", "Detalle.", dobleId, categoria));
        var asignada = new Solicitud("Certificado asignado", "Detalle.", administracionId, categoria);
        asignada.asignar(categoria, dobleId);
        repositorio.saveAndFlush(asignada);
        var anterior = repositorio.saveAndFlush(new Solicitud("Certificado anterior", "Caso sin solicitante."));
        String ruta = RUTA + "/busqueda";

        mockMvc.perform(get(ruta).param("q", "certificado")).andExpect(status().isUnauthorized());
        mockMvc.perform(doble.aplicar(get(ruta).param("q", "certificado").param("tamano", "1")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(2))
                .andExpect(jsonPath("$.contenido[0].id").value(asignada.getId()));
        mockMvc.perform(doble.aplicar(get(ruta).param("q", "certificado").param("tamano", "1").param("pagina", "1")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0].id").value(propia.getId()));
        mockMvc.perform(administracion.aplicar(get(ruta).param("q", "certificado")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.contenido[0].id").value(asignada.getId()));
        mockMvc.perform(administracion.aplicar(get(ruta).param("q", "#" + propia.getId())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
        mockMvc.perform(doble.aplicar(get(ruta).param("q", "#" + anterior.getId())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
        enviar(get(ruta).param("q", "certificado")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(3));

        asignada.reasignar(cuentas.loadUserByUsername("consultas").id());
        entityManager.flush();
        mockMvc.perform(doble.aplicar(get(ruta).param("q", "#" + asignada.getId())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
        mockMvc.perform(doble.aplicar(get(ruta).param("q", "certificado")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.contenido[0].id").value(propia.getId()));
    }

    private org.springframework.test.web.servlet.ResultActions enviar(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder peticion
    ) throws Exception {
        return mockMvc.perform(sesion.aplicar(peticion));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "9223372036854775808"})
    void devuelve400CuandoElIdNoSePuedeLeerComoLong(String id) throws Exception {
        enviar(get(RUTA + "/{id}", id))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
    }

    @ParameterizedTest
    @CsvSource({"POST, /api/solicitudes", "PATCH, /api/solicitudes/1", "PATCH, /api/solicitudes/1/estado"})
    void devuelve400ConElMismoFormatoParaJsonMalFormado(String metodo, String ruta) throws Exception {
        enviar(request(HttpMethod.valueOf(metodo), ruta)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\": "))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("El cuerpo debe contener un JSON válido con los datos de la operación."));
    }

    @Test
    void devuelve200ConLaSolicitudGuardada() throws Exception {
        String titulo = "Error al ingresar";
        String descripcion = "El formulario rechaza mis datos.";
        Solicitud guardada = repositorio.saveAndFlush(new Solicitud(titulo, descripcion));
        entityManager.clear();

        enviar(get(RUTA + "/{id}", guardada.getId()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(guardada.getId()))
                .andExpect(jsonPath("$.titulo").value(titulo))
                .andExpect(jsonPath("$.descripcion").value(descripcion))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.fechaCreacion").isString());
    }

    @Test
    void devuelve404CuandoLaSolicitudNoExiste() throws Exception {
        enviar(get(RUTA + "/{id}", Long.MAX_VALUE))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("No existe una solicitud con el ID " + Long.MAX_VALUE + "."));
    }

    @Test
    void listaLasSolicitudesMasRecientesPrimeroYPermiteAvanzarDePagina() throws Exception {
        Solicitud primera = repositorio.saveAndFlush(new Solicitud("Primera", "Detalle de la primera."));
        Solicitud segunda = repositorio.saveAndFlush(new Solicitud("Segunda", "Detalle de la segunda."));
        long cantidad = repositorio.count();

        enviar(get(RUTA).param("ambito", "TODAS").param("tamano", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido.length()").value(1))
                .andExpect(jsonPath("$.contenido[0].id").value(segunda.getId()))
                .andExpect(jsonPath("$.pagina").value(0))
                .andExpect(jsonPath("$.tamano").value(1))
                .andExpect(jsonPath("$.totalElementos").value(cantidad))
                .andExpect(jsonPath("$.totalPaginas").value(cantidad));

        enviar(get(RUTA).param("ambito", "TODAS").param("pagina", "1").param("tamano", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].id").value(primera.getId()))
                .andExpect(jsonPath("$.pagina").value(1));
    }

    @Test
    void filtraPorEstadoYUsaElTamanoPredeterminado() throws Exception {
        Solicitud pendiente = repositorio.saveAndFlush(new Solicitud("Solicitud pendiente", "Detalle."));

        enviar(get(RUTA).param("ambito", "TODAS").param("estado", "PENDIENTE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].id").value(pendiente.getId()))
                .andExpect(jsonPath("$.contenido[0].estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.tamano").value(20));
    }

    @Test
    void combinaBusquedaYFiltrosAntesDePaginarConFechasInclusivas() throws Exception {
        var primera = repositorio.saveAndFlush(new Solicitud("ÁRBOL de acceso", "Prueba."));
        var segunda = repositorio.saveAndFlush(new Solicitud("Otro título", "Detalle del a\u0301rbol."));
        var fuera = repositorio.saveAndFlush(new Solicitud("Árbol fuera del rango", "Prueba."));
        jdbc.update("UPDATE solicitudes SET fecha_creacion = TIMESTAMPTZ '2026-12-01 00:00:00Z' WHERE id = ?", primera.getId());
        jdbc.update("UPDATE solicitudes SET fecha_creacion = TIMESTAMPTZ '2026-12-01 23:59:59Z' WHERE id = ?", segunda.getId());
        jdbc.update("UPDATE solicitudes SET fecha_creacion = TIMESTAMPTZ '2026-12-02 00:00:00Z' WHERE id = ?", fuera.getId());
        entityManager.clear();

        var consulta = get(RUTA).param("ambito", "TODAS").param("q", "  ARBOL  ")
                .param("categoria", "SIN_CATEGORIA").param("estado", "PENDIENTE")
                .param("responsable", "SIN_RESPONSABLE").param("creadaDesde", "2026-12-01")
                .param("creadaHasta", "2026-12-01").param("antiguasPrimero", "true").param("tamano", "1");
        enviar(consulta).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(2))
                .andExpect(jsonPath("$.contenido[0].id").value(primera.getId()));
        enviar(consulta.param("pagina", "1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].id").value(segunda.getId()));

        enviar(get(RUTA).param("ambito", "TODAS").param("q", "#" + segunda.getId()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.contenido[0].id").value(segunda.getId()));
        enviar(get(RUTA).param("ambito", "TODAS").param("q", "%"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
    }

    @Test
    void restringeLaBandejaYValidaLosFiltrosDeCoordinacion() throws Exception {
        cuentas.crear("trabajador@empresaficticia.com", "Trabajador", SesionDePrueba.CLAVE);
        var trabajador = SesionDePrueba.entrar(mockMvc, "trabajador");
        mockMvc.perform(trabajador.aplicar(get(RUTA + "/bandeja-coordinacion")))
                .andExpect(status().isForbidden());
        mockMvc.perform(trabajador.aplicar(get(RUTA).param("ambito", "TODAS").param("q", "datos")))
                .andExpect(status().isForbidden());
        enviar(get(RUTA).param("ambito", "ASIGNADAS").param("responsable", "SIN_RESPONSABLE"))
                .andExpect(status().isBadRequest());
        enviar(get(RUTA).param("ambito", "TODAS").param("creadaDesde", "2026-12-02")
                .param("creadaHasta", "2026-12-01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void devuelve200ConContenidoVacioCuandoLaPaginaNoTieneSolicitudes() throws Exception {
        long cantidad = repositorio.count();

        enviar(get(RUTA).param("ambito", "TODAS").param("pagina", Long.toString(cantidad)).param("tamano", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido").isEmpty())
                .andExpect(jsonPath("$.totalElementos").value(cantidad));
    }

    @ParameterizedTest
    @ValueSource(strings = {"?pagina=-1", "?tamano=0", "?tamano=101", "?pagina=2147483647&tamano=20",
            "?pagina=abc", "?estado=DESCONOCIDO"})
    void devuelve400EnFormatoComunParaParametrosInvalidos(String consulta) throws Exception {
        enviar(get(RUTA + consulta))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").isString());
    }

    @Test
    void devuelve201YGuardaLaSolicitud() throws Exception {
        String respuesta = enviar(post(RUTA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"titulo":"Error al ingresar","descripcion":"El formulario rechaza mis datos.","categoria":"ACCESO_CUENTAS"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.titulo").value("Error al ingresar"))
                .andExpect(jsonPath("$.descripcion").value("El formulario rechaza mis datos."))
                .andExpect(jsonPath("$.estado").value("PENDIENTE"))
                .andExpect(jsonPath("$.categoria.codigo").value("ACCESO_CUENTAS"))
                .andExpect(jsonPath("$.fechaCreacion").isString())
                .andReturn().getResponse().getContentAsString();

        Number id = JsonPath.read(respuesta, "$.id");
        entityManager.flush();
        entityManager.clear();
        Solicitud guardada = repositorio.findById(id.longValue()).orElseThrow();

        assertEquals("Error al ingresar", guardada.getTitulo());
        assertEquals("El formulario rechaza mis datos.", guardada.getDescripcion());
        assertEquals(EstadoSolicitud.PENDIENTE, guardada.getEstado());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            """
            {"titulo":"   ","descripcion":"Detalle","categoria":"OTROS"}
            """,
            """
            {"titulo":"Error al ingresar","categoria":"OTROS"}
            """,
            """
            {"titulo":"Sin categoría","descripcion":"Detalle"}
            """
    })
    void devuelve400SinGuardarCuandoFaltanDatos(String cuerpo) throws Exception {
        long cantidadInicial = repositorio.count();

        enviar(post(RUTA).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errores[0].campo").isString())
                .andExpect(jsonPath("$.errores[0].mensaje").isString());

        assertEquals(cantidadInicial, repositorio.count());
    }

    @Test
    void devuelve400SinGuardarCuandoElTituloEsDemasiadoLargo() throws Exception {
        long cantidadInicial = repositorio.count();
        String cuerpo = """
                {"titulo":"%s","descripcion":"Detalle","categoria":"OTROS"}
                """.formatted("x".repeat(151));

        enviar(post(RUTA).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest());

        assertEquals(cantidadInicial, repositorio.count());
    }
}
