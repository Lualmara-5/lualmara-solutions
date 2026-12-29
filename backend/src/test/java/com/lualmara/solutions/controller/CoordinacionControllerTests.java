package com.lualmara.solutions.controller;

import com.lualmara.solutions.identidad.Cuentas;
import com.lualmara.solutions.identidad.Rol;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Set;

import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CoordinacionControllerTests {

    private static final String RUTA = "/api/coordinacion";
    private static final String CATEGORIA = "ACCESO_CUENTAS";

    @Autowired MockMvc mvc;
    @Autowired Cuentas cuentas;
    @Autowired JdbcTemplate jdbc;

    private long coordinador;
    private long trabajador;
    private long ana;
    private long bruno;
    private SesionDePrueba sesion;

    @BeforeEach
    void prepararCuentas() throws Exception {
        coordinador = cuenta("coordinador", Set.of(Rol.COORDINADOR));
        trabajador = cuenta("trabajador", Set.of());
        ana = cuenta("ana", Set.of(Rol.RESPONSABLE));
        bruno = cuenta("bruno", Set.of(Rol.RESPONSABLE));
        sesion = SesionDePrueba.entrar(mvc, "coordinador");
    }

    @Test
    void muestraActivasYCupoAprobadoInclusoParaUnaResponsableIndisponible() throws Exception {
        long clara = cuenta("clara", Set.of(Rol.RESPONSABLE));
        String fecha = "2025-01-10T00:00:00Z";
        jdbc.update("UPDATE cuentas SET disponible = false WHERE id = ?", ana);
        solicitud("ASIGNADA", fecha, ana);
        long enProceso = solicitud("EN_PROCESO", fecha, ana);
        solicitud("REABIERTA", fecha, ana);
        solicitud("RESUELTA", fecha, ana);
        solicitud("CERRADA", fecha, ana);
        long pendienteDeAprobacion = solicitud("EN_PROCESO", fecha, bruno);
        jdbc.update("""
                INSERT INTO reducciones_capacidad
                    (solicitud_id, responsable_id, limite, motivo, aprobada, decidida_por, decidida_en)
                VALUES (?, ?, 2, 'Reducción aprobada', true, ?, clock_timestamp())
                """, enProceso, ana, coordinador);
        jdbc.update("""
                INSERT INTO reducciones_capacidad (solicitud_id, responsable_id, limite, motivo)
                VALUES (?, ?, 1, 'Petición pendiente')
                """, pendienteDeAprobacion, bruno);

        mvc.perform(sesion.aplicar(get(RUTA + "/carga")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(Long.toString(ana)))
                .andExpect(jsonPath("$[0].solicitudesActivas").value(3))
                .andExpect(jsonPath("$[0].limite").value(2))
                .andExpect(jsonPath("$[0].disponible").value(false))
                .andExpect(jsonPath("$[1].solicitudesActivas").value(1))
                .andExpect(jsonPath("$[1].limite").value(3))
                .andExpect(jsonPath("$[1].disponible").value(true))
                .andExpect(jsonPath("$[2].id").value(Long.toString(clara)))
                .andExpect(jsonPath("$[2].solicitudesActivas").value(0));
    }

    @Test
    void mideLaPrimeraOcurrenciaDeCadaHitoYRespetaLosLimitesUtc() throws Exception {
        long primera = solicitud("REABIERTA", "2025-01-09T22:00:00Z", ana);
        asignar(primera, "2025-01-10T00:00:00Z");
        resolver(primera, "2025-01-10T04:00:00Z");
        resolver(primera, "2025-01-11T08:00:00Z");

        long segunda = solicitud("CERRADA", "2025-01-11T08:00:00Z", ana);
        asignar(segunda, "2025-01-11T12:00:00Z");
        resolver(segunda, "2025-01-11T20:00:00Z");
        cerrar(segunda, "2025-01-11T23:59:59Z");

        long anterior = solicitud("RESUELTA", "2025-01-08T00:00:00Z", bruno);
        asignar(anterior, "2025-01-09T10:00:00Z");
        resolver(anterior, "2025-01-09T20:00:00Z");
        resolver(anterior, "2025-01-10T10:00:00Z");
        jdbc.update("""
                INSERT INTO reasignaciones_solicitud
                    (solicitud_id, responsable_anterior_id, motivo, fecha_solicitud,
                     finalizada_por_id, responsable_nuevo_id, fecha_fin)
                VALUES (?, ?, 'Cambio de responsable', TIMESTAMPTZ '2025-01-10 00:00Z',
                        ?, ?, TIMESTAMPTZ '2025-01-10 01:00Z')
                """, anterior, ana, coordinador, bruno);

        long posterior = solicitud("CERRADA", "2025-01-11T22:00:00Z", ana);
        asignar(posterior, "2025-01-12T00:00:00Z");
        resolver(posterior, "2025-01-12T00:00:00Z");
        cerrar(posterior, "2025-01-12T00:00:00Z");
        long sinHistorial = solicitud("CERRADA", "2025-01-11T00:00:00Z", ana);
        long cerradoAlInicio = solicitud("CERRADA", "2025-01-04T00:00:00Z", ana);
        resolver(cerradoAlInicio, "2025-01-08T00:00:00Z");
        cerrar(cerradoAlInicio, "2025-01-10T00:00:00Z");

        mvc.perform(sesion.aplicar(get(RUTA + "/tiempos")).param("desde", "2025-01-10").param("hasta", "2025-01-11"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.primeraAsignacion.casos").value(2))
                .andExpect(jsonPath("$.primeraAsignacion.horas").value(3.0))
                .andExpect(jsonPath("$.primeraResolucion.casos").value(2))
                .andExpect(jsonPath("$.primeraResolucion.horas").value(9.0))
                .andExpect(jsonPath("$.volumen.creadas").value(3))
                .andExpect(jsonPath("$.volumen.resueltasPrimeraVez").value(2))
                .andExpect(jsonPath("$.volumen.cerradas").value(2));

        String solicitudes = "/api/solicitudes";
        mvc.perform(sesion.aplicar(get(solicitudes)).param("ambito", "TODAS")
                        .param("creadaDesde", "2025-01-10").param("creadaHasta", "2025-01-11"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(3))
                .andExpect(jsonPath("$.contenido[*].id",
                        containsInAnyOrder((int) segunda, (int) posterior, (int) sinHistorial)));
        mvc.perform(sesion.aplicar(get(solicitudes)).param("ambito", "TODAS").param("hito", "PRIMERA_RESOLUCION")
                        .param("hitoDesde", "2025-01-10").param("hitoHasta", "2025-01-11"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(2))
                .andExpect(jsonPath("$.contenido[*].id", containsInAnyOrder((int) primera, (int) segunda)));
        mvc.perform(sesion.aplicar(get(solicitudes)).param("ambito", "TODAS").param("hito", "CIERRE")
                        .param("hitoDesde", "2025-01-10").param("hitoHasta", "2025-01-11").param("tamano", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElementos").value(2))
                .andExpect(jsonPath("$.contenido[0].id").value(segunda));
        mvc.perform(sesion.aplicar(get(solicitudes)).param("ambito", "TODAS").param("hito", "CIERRE")
                        .param("hitoDesde", "2025-01-10").param("hitoHasta", "2025-01-11").param("tamano", "1").param("pagina", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.contenido[0].id").value(cerradoAlInicio));
    }

    @Test
    void distingueDuracionCeroDeUnaMedianaSinDatos() throws Exception {
        String fecha = "2025-02-01T00:00:00Z";
        asignar(solicitud("ASIGNADA", fecha, ana), fecha);
        mvc.perform(sesion.aplicar(get(RUTA + "/tiempos")).param("desde", "2025-02-01").param("hasta", "2025-02-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.primeraAsignacion.casos").value(1))
                .andExpect(jsonPath("$.primeraAsignacion.horas").value(0.0))
                .andExpect(jsonPath("$.primeraResolucion.casos").value(0))
                .andExpect(jsonPath("$.primeraResolucion.horas").value(nullValue()));
    }

    @Test
    void exigeCoordinacionYUnPeriodoValido() throws Exception {
        mvc.perform(get(RUTA + "/carga")).andExpect(status().isUnauthorized());
        var responsable = SesionDePrueba.entrar(mvc, "ana");
        mvc.perform(responsable.aplicar(get(RUTA + "/carga"))).andExpect(status().isForbidden());
        mvc.perform(responsable.aplicar(get(RUTA + "/tiempos"))
                        .param("desde", "2025-01-10").param("hasta", "2025-01-11"))
                .andExpect(status().isForbidden());
        mvc.perform(sesion.aplicar(get(RUTA + "/tiempos")).param("desde", "2025-01-12").param("hasta", "2025-01-11"))
                .andExpect(status().isBadRequest());
        mvc.perform(sesion.aplicar(get(RUTA + "/tiempos")).param("desde", "2025-02-31").param("hasta", "2025-03-01"))
                .andExpect(status().isBadRequest());
        mvc.perform(sesion.aplicar(get(RUTA + "/tiempos"))).andExpect(status().isBadRequest());
        mvc.perform(sesion.aplicar(get("/api/solicitudes")).param("ambito", "TODAS").param("hito", "CIERRE"))
                .andExpect(status().isBadRequest());
        mvc.perform(responsable.aplicar(get("/api/solicitudes")).param("ambito", "TODAS").param("hito", "CIERRE")
                        .param("hitoDesde", "2025-01-10").param("hitoHasta", "2025-01-11"))
                .andExpect(status().isForbidden());
    }

    private long cuenta(String nombre, Set<Rol> roles) {
        cuentas.crear(nombre + "@empresaficticia.com", nombre, SesionDePrueba.CLAVE);
        cuentas.actualizarRoles(nombre, roles);
        return cuentas.loadUserByUsername(nombre).id();
    }

    private long solicitud(String estado, String fecha, long responsable) {
        return jdbc.queryForObject("""
                INSERT INTO solicitudes (titulo, descripcion, estado, fecha_creacion, solicitante_id,
                                         responsable_id, categoria_codigo)
                VALUES ('Solicitud de prueba', 'Detalle', ?, ?, ?, ?, ?) RETURNING id
                """, Long.class, estado, OffsetDateTime.parse(fecha), trabajador, responsable, CATEGORIA);
    }

    private void asignar(long id, String fecha) {
        jdbc.update("""
                INSERT INTO asignaciones_solicitud (solicitud_id, autor_id, responsable_id, categoria_asignada, fecha)
                VALUES (?, ?, ?, ?, ?)
                """, id, coordinador, ana, CATEGORIA, OffsetDateTime.parse(fecha));
    }

    private void resolver(long id, String fecha) {
        jdbc.update("""
                INSERT INTO cambios_estado_solicitud (solicitud_id, autor_id, fecha, estado_anterior, estado_nuevo, solucion)
                VALUES (?, ?, ?, 'EN_PROCESO', 'RESUELTA', 'Solución registrada')
                """, id, ana, OffsetDateTime.parse(fecha));
    }

    private void cerrar(long id, String fecha) {
        jdbc.update("""
                INSERT INTO cambios_estado_solicitud (solicitud_id, autor_id, fecha, estado_anterior, estado_nuevo)
                VALUES (?, ?, ?, 'RESUELTA', 'CERRADA')
                """, id, trabajador, OffsetDateTime.parse(fecha));
    }
}
