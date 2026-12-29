package com.lualmara.solutions.controller;

import com.lualmara.solutions.identidad.Cuentas;
import com.lualmara.solutions.identidad.Rol;
import com.lualmara.solutions.model.Solicitud;
import com.lualmara.solutions.repository.CategoriaSolicitudRepository;
import com.lualmara.solutions.repository.SolicitudRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

import static com.lualmara.solutions.controller.SesionDePrueba.CLAVE;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class IdentidadControllerTests {

    private static final String SOLICITUDES = "/api/solicitudes";

    @Autowired MockMvc mvc;
    @Autowired Cuentas cuentas;
    @Autowired SolicitudRepository solicitudes;
    @Autowired CategoriaSolicitudRepository categorias;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entidad;

    @BeforeEach
    void prepararCuentas() {
        cuentas.crear("luimartinezra@empresaficticia.com", "Luis Martínez", CLAVE);
        cuentas.crear("compania@empresaficticia.com", "Compañera", CLAVE);
        cuentas.crear("coordinacion@empresaficticia.com", "Coordinación", CLAVE);
        cuentas.actualizarRoles("luimartinezra", Set.of(Rol.RESPONSABLE));
        cuentas.actualizarRoles("coordinacion", Set.of(Rol.COORDINADOR));
    }

    @Test
    void admiteUsuarioCortoNormalizadoYDevuelvePerfilConAmbosRoles() throws Exception {
        mvc.perform(get("/api/sesion/perfil")).andExpect(status().isUnauthorized());
        mvc.perform(get(SOLICITUDES)).andExpect(status().isUnauthorized());
        mvc.perform(SesionDePrueba.conCsrf(mvc, post("/api/sesion/entrar"))
                        .param("username", "luimartinezra@empresaficticia.com").param("password", CLAVE))
                .andExpect(status().isUnauthorized());
        mvc.perform(SesionDePrueba.conCsrf(mvc, post("/api/sesion/entrar"))
                        .param("username", "luimartinezra").param("password", "clave-incorrecta"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/sesion/entrar").param("username", "luimartinezra").param("password", CLAVE))
                .andExpect(status().isForbidden());

        var sesion = SesionDePrueba.entrar(mvc, "  LUIMARTINEZRA  ");
        mvc.perform(sesion.aplicar(get("/api/sesion/perfil")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuario").value("luimartinezra"))
                .andExpect(jsonPath("$.correo").value("luimartinezra@empresaficticia.com"))
                .andExpect(jsonPath("$.nombre").value("Luis Martínez"))
                .andExpect(jsonPath("$.roles", containsInAnyOrder("TRABAJADOR", "RESPONSABLE")))
                .andExpect(jsonPath("$.password").doesNotExist());
        mvc.perform(post("/api/sesion/salir").session(sesion.sesion()))
                .andExpect(status().isForbidden());
        mvc.perform(sesion.aplicar(post("/api/sesion/salir"))).andExpect(status().isNoContent());
        org.junit.jupiter.api.Assertions.assertTrue(sesion.sesion().isInvalid());
        mvc.perform(get("/api/sesion/perfil")).andExpect(status().isUnauthorized());
    }

    @Test
    void separaPropiasAsignadasYTodasYProtegeLasEscrituras() throws Exception {
        var dual = SesionDePrueba.entrar(mvc, "luimartinezra");
        var colega = SesionDePrueba.entrar(mvc, "compania");
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        Long idDual = cuentas.loadUserByUsername("luimartinezra").id();
        Long idColega = cuentas.loadUserByUsername("compania").id();
        Long idAsignada = solicitudes.saveAndFlush(new Solicitud("Asignada", "Detalle", idColega)).getId();
        Long legado = solicitudes.saveAndFlush(new Solicitud("Anterior a identidad", "Detalle")).getId();
        jdbc.update("update solicitudes set responsable_id = ? where id = ?", idDual, idAsignada);
        entidad.clear();

        mvc.perform(post(SOLICITUDES).session(dual.sesion()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Propia\",\"descripcion\":\"Detalle\",\"categoria\":\"OTROS\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(dual.aplicar(post(SOLICITUDES)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Propia\",\"descripcion\":\"Detalle\",\"categoria\":\"OTROS\"}"))
                .andExpect(status().isCreated());
        var propia = solicitudes.buscarFiltradas(idDual, null, null, null, false, false, org.springframework.data.domain.Pageable.unpaged())
                .getContent().getFirst();
        assertEquals(idDual, propia.getSolicitanteId());

        mvc.perform(dual.aplicar(get(SOLICITUDES))).andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[*].id").value(org.hamcrest.Matchers.contains(propia.getId().intValue())));
        mvc.perform(dual.aplicar(get(SOLICITUDES)).param("ambito", "ASIGNADAS"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0].id").value(idAsignada));
        mvc.perform(dual.aplicar(get(SOLICITUDES)).param("ambito", "TODAS")).andExpect(status().isForbidden());
        mvc.perform(colega.aplicar(get(SOLICITUDES)).param("ambito", "ASIGNADAS")).andExpect(status().isForbidden());
        mvc.perform(coordinacion.aplicar(get(SOLICITUDES)).param("ambito", "TODAS")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(solicitudes.count()));
        mvc.perform(colega.aplicar(get(SOLICITUDES + "/{id}", propia.getId()))).andExpect(status().isNotFound());
        mvc.perform(dual.aplicar(get(SOLICITUDES + "/{id}", legado))).andExpect(status().isNotFound());
        mvc.perform(coordinacion.aplicar(get(SOLICITUDES + "/{id}", legado))).andExpect(status().isOk());

        mvc.perform(dual.aplicar(patch(SOLICITUDES + "/{id}", idAsignada))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"titulo\":\"Cambio\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(dual.aplicar(patch(SOLICITUDES + "/{id}/estado", propia.getId()))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"EN_PROCESO\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(dual.aplicar(patch(SOLICITUDES + "/{id}/estado", idAsignada))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"EN_PROCESO\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void exponeCatalogoEmpresarialYProtegeElCambioDeCategoria() throws Exception {
        var solicitante = SesionDePrueba.entrar(mvc, "compania");
        var responsable = SesionDePrueba.entrar(mvc, "luimartinezra");
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        mvc.perform(get("/api/categorias")).andExpect(status().isUnauthorized());
        mvc.perform(solicitante.aplicar(get("/api/categorias"))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].codigo").value("ACCESO_CUENTAS"))
                .andExpect(jsonPath("$[6].codigo").value("VACACIONES_PERMISOS"))
                .andExpect(jsonPath("$[9].nombre").value("Otros / No lo sé"));

        mvc.perform(solicitante.aplicar(post(SOLICITUDES)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Constancia\",\"descripcion\":\"Solicitud de prueba.\",\"categoria\":\"INVALIDA\"}"))
                .andExpect(status().isBadRequest());
        var creada = mvc.perform(solicitante.aplicar(post(SOLICITUDES)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Constancia\",\"descripcion\":\"Solicitud de prueba.\",\"categoria\":\"OTROS\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.categoria.codigo").value("OTROS"))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) com.jayway.jsonpath.JsonPath.read(creada, "$.id")).longValue();

        String cambio = "{\"categoria\":\"DOCUMENTOS_CERTIFICADOS\"}";
        mvc.perform(coordinacion.aplicar(patch(SOLICITUDES + "/{id}", id))
                        .contentType(MediaType.APPLICATION_JSON).content(cambio))
                .andExpect(status().isForbidden());
        mvc.perform(responsable.aplicar(patch(SOLICITUDES + "/{id}", id))
                        .contentType(MediaType.APPLICATION_JSON).content(cambio))
                .andExpect(status().isNotFound());
        mvc.perform(solicitante.aplicar(patch(SOLICITUDES + "/{id}", id))
                        .contentType(MediaType.APPLICATION_JSON).content(cambio))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoria.nombre").value("Documentos y certificados"));

        entidad.flush();
        Long idResponsable = cuentas.loadUserByUsername("luimartinezra").id();
        jdbc.update("update solicitudes set responsable_id = ?, estado = 'ASIGNADA' where id = ?", idResponsable, id);
        entidad.clear();
        mvc.perform(responsable.aplicar(patch(SOLICITUDES + "/{id}/estado", id))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"estado\":\"EN_PROCESO\"}"))
                .andExpect(status().isOk());
        mvc.perform(solicitante.aplicar(patch(SOLICITUDES + "/{id}", id)).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Cambio rechazado\",\"categoria\":\"VACACIONES_PERMISOS\"}"))
                .andExpect(status().isConflict());
        mvc.perform(solicitante.aplicar(get(SOLICITUDES + "/{id}", id)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titulo").value("Constancia"))
                .andExpect(jsonPath("$.categoria.codigo").value("DOCUMENTOS_CERTIFICADOS"));
    }

    @Test
    void combinaCategoriaYEstadoDentroDelAmbitoYConservaLasFilasAnteriores() throws Exception {
        var dual = SesionDePrueba.entrar(mvc, "luimartinezra");
        var coordinacion = SesionDePrueba.entrar(mvc, "coordinacion");
        Long idDual = cuentas.loadUserByUsername("luimartinezra").id();
        Long idColega = cuentas.loadUserByUsername("compania").id();
        var vacaciones = categorias.findById("VACACIONES_PERMISOS").orElseThrow();
        Long propia = solicitudes.saveAndFlush(new Solicitud("Propia", "Detalle", idDual, vacaciones)).getId();
        Long asignada = solicitudes.saveAndFlush(new Solicitud("Asignada", "Detalle", idColega, vacaciones)).getId();
        Long legado = solicitudes.saveAndFlush(new Solicitud("Anterior", "Detalle")).getId();
        jdbc.update("update solicitudes set responsable_id = ?, estado = 'EN_PROCESO' where id = ?", idDual, asignada);
        entidad.clear();

        mvc.perform(dual.aplicar(get(SOLICITUDES)).param("categoria", "VACACIONES_PERMISOS").param("estado", "PENDIENTE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.contenido[0].id").value(propia));
        mvc.perform(dual.aplicar(get(SOLICITUDES)).param("ambito", "ASIGNADAS")
                        .param("categoria", "VACACIONES_PERMISOS").param("estado", "EN_PROCESO"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(1))
                .andExpect(jsonPath("$.contenido[0].id").value(asignada));
        mvc.perform(dual.aplicar(get(SOLICITUDES)).param("ambito", "ASIGNADAS")
                        .param("categoria", "VACACIONES_PERMISOS").param("estado", "PENDIENTE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
        mvc.perform(coordinacion.aplicar(get(SOLICITUDES)).param("ambito", "TODAS")
                        .param("categoria", "VACACIONES_PERMISOS").param("tamano", "1").param("pagina", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(2))
                .andExpect(jsonPath("$.contenido[0].id").value(propia));
        mvc.perform(coordinacion.aplicar(get(SOLICITUDES)).param("ambito", "TODAS").param("categoria", "SIN_CATEGORIA"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0].id").value(legado))
                .andExpect(jsonPath("$.contenido[0].categoria").value(org.hamcrest.Matchers.nullValue()));
        mvc.perform(dual.aplicar(get(SOLICITUDES)).param("categoria", "SIN_CATEGORIA"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(0));
    }

    @Test
    void revocarRolInvalidaSesionYConservaElRolTrabajador() throws Exception {
        var sesion = SesionDePrueba.entrar(mvc, "luimartinezra");
        cuentas.actualizarRoles("luimartinezra", Set.of());
        mvc.perform(sesion.aplicar(get("/api/sesion/perfil"))).andExpect(status().isUnauthorized());

        var nueva = SesionDePrueba.entrar(mvc, "luimartinezra");
        mvc.perform(nueva.aplicar(get("/api/sesion/perfil")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", containsInAnyOrder("TRABAJADOR")));
        mvc.perform(nueva.aplicar(get(SOLICITUDES)).param("ambito", "ASIGNADAS"))
                .andExpect(status().isForbidden());
    }

    @Test
    void administradorListaCuentasYRegistraAltasYBajasDeResponsable() throws Exception {
        cuentas.actualizarRoles("coordinacion", Set.of(Rol.COORDINADOR, Rol.ADMINISTRADOR));
        var admin = SesionDePrueba.entrar(mvc, "coordinacion");
        var trabajadora = SesionDePrueba.entrar(mvc, "compania");
        Long titular = cuentas.loadUserByUsername("compania").id();
        Long autor = cuentas.loadUserByUsername("coordinacion").id();

        mvc.perform(admin.aplicar(get("/api/usuarios")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].usuario", containsInAnyOrder("luimartinezra", "compania", "coordinacion")))
                .andExpect(jsonPath("$[*].claveHash").doesNotExist());

        cambiarRol(admin, titular, Rol.RESPONSABLE, true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(titular.toString()))
                .andExpect(jsonPath("$.roles", containsInAnyOrder("TRABAJADOR", "RESPONSABLE")));
        cambiarRol(admin, titular, Rol.RESPONSABLE, true).andExpect(status().isOk());
        mvc.perform(trabajadora.aplicar(get("/api/sesion/perfil"))).andExpect(status().isUnauthorized());
        var responsable = SesionDePrueba.entrar(mvc, "compania");
        mvc.perform(responsable.aplicar(get(SOLICITUDES)).param("ambito", "ASIGNADAS"))
                .andExpect(status().isOk());

        cambiarRol(admin, titular, Rol.RESPONSABLE, false)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", containsInAnyOrder("TRABAJADOR")));
        mvc.perform(responsable.aplicar(get("/api/sesion/perfil"))).andExpect(status().isUnauthorized());
        var sinRol = SesionDePrueba.entrar(mvc, "compania");
        mvc.perform(sinRol.aplicar(get(SOLICITUDES)).param("ambito", "ASIGNADAS"))
                .andExpect(status().isForbidden());

        assertEquals(List.of(true, false), jdbc.queryForList("""
                select asignado from cambios_roles
                where cuenta_id = ? and autor_id = ? and operador is null and rol = 'RESPONSABLE' and fecha is not null
                order by id
                """, Boolean.class, titular, autor));
        assertEquals(1L, jdbc.queryForObject("""
                select count(*) from cambios_roles
                where cuenta_id = ? and autor_id is null and operador is not null and rol = 'ADMINISTRADOR'
                """, Long.class, autor));
    }

    @Test
    void soloAdministracionGestionaUsuariosYLaWebProtegeLosRolesReservados() throws Exception {
        var soloCoordinador = SesionDePrueba.entrar(mvc, "coordinacion");
        Long titular = cuentas.loadUserByUsername("compania").id();
        mvc.perform(get("/api/usuarios")).andExpect(status().isUnauthorized());
        mvc.perform(soloCoordinador.aplicar(get("/api/usuarios"))).andExpect(status().isForbidden());
        cambiarRol(soloCoordinador, titular, Rol.RESPONSABLE, true).andExpect(status().isForbidden());

        cuentas.actualizarRoles("coordinacion", Set.of(Rol.COORDINADOR, Rol.ADMINISTRADOR));
        var admin = SesionDePrueba.entrar(mvc, "coordinacion");
        cambiarRol(admin, titular, Rol.ADMINISTRADOR, true).andExpect(status().isForbidden());
        cambiarRol(admin, titular, Rol.TRABAJADOR, false).andExpect(status().isForbidden());
        cambiarRol(admin, Long.MAX_VALUE, Rol.RESPONSABLE, true).andExpect(status().isNotFound());
        mvc.perform(put("/api/usuarios/{id}/roles/RESPONSABLE", titular)
                        .session(admin.sesion()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"asignado\":true}"))
                .andExpect(status().isForbidden());
        mvc.perform(admin.aplicar(put("/api/usuarios/{id}/roles/RESPONSABLE", titular))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
    }

    private org.springframework.test.web.servlet.ResultActions cambiarRol(
            SesionDePrueba sesion, Long id, Rol rol, boolean asignado
    ) throws Exception {
        return mvc.perform(sesion.aplicar(put("/api/usuarios/{id}/roles/{rol}", id, rol))
                .contentType(MediaType.APPLICATION_JSON).content("{\"asignado\":%s}".formatted(asignado)));
    }

    @Test
    void elAltaRechazaDuplicadosYCorreosExternos() {
        assertThrows(IllegalArgumentException.class,
                () -> cuentas.crear("LUIMARTINEZRA@EMPRESAFICTICIA.COM", "Duplicada", CLAVE));
        assertThrows(IllegalArgumentException.class,
                () -> cuentas.crear("trabajador@externo.example", "Externa", CLAVE));
    }
}
