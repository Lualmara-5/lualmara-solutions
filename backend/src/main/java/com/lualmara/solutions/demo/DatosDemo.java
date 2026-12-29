package com.lualmara.solutions.demo;

import com.lualmara.solutions.dto.CambiarPrioridadSolicitudRequest;
import com.lualmara.solutions.identidad.Cuentas;
import com.lualmara.solutions.identidad.Rol;
import com.lualmara.solutions.identidad.UsuarioAutenticado;
import com.lualmara.solutions.model.EstadoSolicitud;
import com.lualmara.solutions.model.Solicitud;
import com.lualmara.solutions.service.AdjuntosSolicitudService;
import com.lualmara.solutions.service.AsignacionService;
import com.lualmara.solutions.service.CapacidadService;
import com.lualmara.solutions.service.SolicitudService;
import jakarta.persistence.EntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Component
public class DatosDemo {

    private static final String DOMINIO = "@empresaficticia.com";
    private static final String DOCUMENTOS = "DOCUMENTOS_CERTIFICADOS";
    private static final String ACCESO = "ACCESO_CUENTAS";
    private static final String OTROS = "OTROS";
    private static final ZoneId BOGOTA = ZoneId.of("America/Bogota");
    private static final List<Especialista> ESPECIALISTAS = List.of(
            new Especialista("ACCESO_CUENTAS", "andresacosta", "Andrés Acosta", "Demo-BA53478EEB4EF4FD799A", null),
            new Especialista("EQUIPOS_PERIFERICOS", "mateorios", "Mateo Ríos", "Demo-78FD5F0B6C9790305211", "Teclado de reemplazo"),
            new Especialista("SOFTWARE_APLICACIONES", "valemolina", "Valeria Molina", "Demo-28808C875B757946FB31", "Actualización de una aplicación"),
            new Especialista("RED_CONECTIVIDAD", "nicomendez", "Nicolás Méndez", "Demo-3881ACFCC7A18F74D64B", "Revisión de conectividad"),
            new Especialista("RECURSOS_HUMANOS", "lauragil", "Laura Gil", "Demo-CF108BF5A99221F25B70", "Actualización de datos laborales"),
            new Especialista("DOCUMENTOS_CERTIFICADOS", "pauburitica", "Paula Buriticá", "Demo-E6293C6258F2490D619F", null),
            new Especialista("VACACIONES_PERMISOS", "isabelvega", "Isabel Vega", "Demo-984EBD7AA1D73B3ECF42", "Consulta sobre vacaciones"),
            new Especialista("NOMINA_BENEFICIOS", "julianpardo", "Julián Pardo", "Demo-D1D2C5D2C836031EB4A3", "Consulta de beneficios"),
            new Especialista("INSTALACIONES_SERVICIOS", "camirojas", "Camila Rojas", "Demo-8934F7AE0D527A5D0403", "Revisión de sala compartida"),
            new Especialista(OTROS, "tomassuarez", "Tomás Suárez", "Demo-8506E4EC46D817C28964", "Orientación para una solicitud")
    );

    private final Cuentas cuentas;
    private final SolicitudService solicitudes;
    private final AsignacionService asignaciones;
    private final CapacidadService capacidad;
    private final AdjuntosSolicitudService adjuntos;
    private final JdbcTemplate jdbc;
    private final EntityManager entidad;

    public DatosDemo(Cuentas cuentas, SolicitudService solicitudes, AsignacionService asignaciones,
                     CapacidadService capacidad, AdjuntosSolicitudService adjuntos, JdbcTemplate jdbc, EntityManager entidad) {
        this.cuentas = cuentas;
        this.solicitudes = solicitudes;
        this.asignaciones = asignaciones;
        this.capacidad = capacidad;
        this.adjuntos = adjuntos;
        this.jdbc = jdbc;
        this.entidad = entidad;
    }

    @Transactional(rollbackFor = IOException.class)
    public void preparar() throws IOException {
        if (!Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT current_database() = 'lualmara_solutions_demo' AND current_user = 'lualmara_demo'
                """, Boolean.class))) {
            throw new IllegalStateException("La carga requiere la base lualmara_solutions_demo y el usuario lualmara_demo.");
        }
        jdbc.execute("SELECT pg_advisory_xact_lock(830016)");
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS demo_cargas (
                    nombre text PRIMARY KEY
                )
                """);
        if (registrarCarga("fase8")) {
            prepararSolicitudesBase();
        }
        if (registrarCarga("estados_cupo_dashboard")) {
            prepararEstadosCupo();
        }
    }

    private boolean registrarCarga(String nombre) {
        return jdbc.update("INSERT INTO demo_cargas (nombre) VALUES (?) ON CONFLICT DO NOTHING", nombre) == 1;
    }

    private void prepararSolicitudesBase() throws IOException {
        if (Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM cuentas)", Boolean.class))) {
            throw new IllegalStateException("Usa una base de demo vacía para la primera carga.");
        }

        var solicitante = cuenta("luimartinezra", "Luis Martínez", "Demo-4AC8AB8ED7DFC64136BC71E89546", Set.of());
        var coordinacion = cuenta("secadavid", "David Secada", "Demo-7A48A8F94FE94EA03AB9E6851F65", Set.of(Rol.COORDINADOR));
        var apoyo = cuenta("dagarzon", "Daniel Garzón", "Demo-DBCC4801059195635F15D9732077", Set.of(Rol.RESPONSABLE));
        cuentas.actualizarEspecialidades("dagarzon", Set.of(DOCUMENTOS));

        var responsables = new HashMap<String, UsuarioAutenticado>();
        for (Especialista especialista : ESPECIALISTAS) {
            var cuenta = cuenta(especialista.usuario(), especialista.nombre(), especialista.clave(), Set.of(Rol.RESPONSABLE));
            cuentas.actualizarEspecialidades(especialista.usuario(), Set.of(especialista.categoria()));
            responsables.put(especialista.categoria(), cuenta);
        }
        entidad.flush();

        solicitudes.crear(solicitante, "Demo · Certificado por asignar",
                "Solicitud ficticia de un certificado laboral.", DOCUMENTOS);
        var evidencias = solicitudes.crear(solicitante, "Demo · Certificado con evidencias",
                "Validar la información de un certificado de ejemplo.", DOCUMENTOS);
        var responsableDocumentos = responsables.get(DOCUMENTOS);
        asignaciones.confirmar(coordinacion, evidencias.getId(), DOCUMENTOS, responsableDocumentos.id(), null,
                new CambiarPrioridadSolicitudRequest("ALTA", "Trámite ficticio con plazo próximo."));
        solicitudes.cambiarEstado(responsableDocumentos, evidencias.getId(), EstadoSolicitud.EN_PROCESO, null);
        solicitudes.comentar(responsableDocumentos, evidencias.getId(), "Estoy revisando los datos de prueba.");
        adjuntos.subir(solicitante, evidencias.getId(), new Archivo("certificado-ficticio.pdf", "application/pdf", pdf()));
        byte[] imagen = Base64.getDecoder().decode(
                "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jL0sAAAAASUVORK5CYII=");
        adjuntos.subir(solicitante, evidencias.getId(), new Archivo("captura-ficticia.png", "image/png", imagen));

        LocalDate hoy = LocalDate.now(BOGOTA);
        var responsableAcceso = responsables.get(ACCESO);
        resolver(solicitante, responsableAcceso, coordinacion, "Demo · Confirmación con un recordatorio", haceDiasHabiles(hoy, 4));
        resolver(solicitante, responsableAcceso, coordinacion, "Demo · Confirmación con dos recordatorios", haceDiasHabiles(hoy, 8));
        agregarAsignada(apoyo, coordinacion, responsableAcceso, ACCESO, "Solicitud de otra cuenta");
        agregarAsignada(solicitante, coordinacion, apoyo, DOCUMENTOS, "Certificado asignado a Daniel");

        for (Especialista especialista : ESPECIALISTAS) {
            if (especialista.titulo() != null) {
                agregarAsignada(solicitante, coordinacion, responsables.get(especialista.categoria()),
                        especialista.categoria(), especialista.titulo());
            }
        }
    }

    private void prepararEstadosCupo() {
        var solicitante = cuentas.loadUserByUsername("luimartinezra");
        var coordinacion = cuentas.loadUserByUsername("secadavid");
        var cupoCompleto = responsableDashboard("demo.andreslopez", "Andrés López", "Demo-CupoCompleto-921F");
        var sobreCupo = responsableDashboard("demo.sofiacastro", "Sofía Castro", "Demo-SobreElCupo-425B");
        var indisponible = responsableDashboard("demo.diegovargas", "Diego Vargas", "Demo-Indisponible-876A");
        entidad.flush();

        for (String titulo : List.of("Consulta de atención interna", "Datos de una solicitud", "Seguimiento de una consulta")) {
            agregarAsignada(solicitante, coordinacion, cupoCompleto, OTROS, titulo);
        }

        var enProceso = agregarAsignada(solicitante, coordinacion, sobreCupo, OTROS, "Atención con cupo temporal");
        agregarAsignada(solicitante, coordinacion, sobreCupo, OTROS, "Consulta pendiente de atención");
        solicitudes.cambiarEstado(sobreCupo, enProceso.getId(), EstadoSolicitud.EN_PROCESO, null);
        capacidad.pedir(sobreCupo, enProceso.getId(), 1, "Reducción temporal de ejemplo para el dashboard.");
        var reduccion = capacidad.vigentes(Set.of(enProceso.getId())).get(enProceso.getId());
        capacidad.decidir(coordinacion, enProceso.getId(), reduccion.id(), true);

        agregarAsignada(solicitante, coordinacion, indisponible, OTROS, "Atención antes de pausa");
        cuentas.cambiarDisponibilidad(indisponible, false);
    }

    private UsuarioAutenticado responsableDashboard(String usuario, String nombre, String clave) {
        var responsable = cuenta(usuario, nombre, clave, Set.of(Rol.RESPONSABLE));
        cuentas.actualizarEspecialidades(usuario, Set.of(OTROS));
        return responsable;
    }

    private UsuarioAutenticado cuenta(String usuario, String nombre, String clave, Set<Rol> roles) {
        cuentas.crear(usuario + DOMINIO, nombre, clave);
        if (!roles.isEmpty()) {
            cuentas.actualizarRoles(usuario, roles);
        }
        return cuentas.loadUserByUsername(usuario);
    }

    private Solicitud agregarAsignada(UsuarioAutenticado solicitante, UsuarioAutenticado coordinacion,
                                      UsuarioAutenticado responsable, String categoria, String titulo) {
        Solicitud caso = solicitudes.crear(solicitante, "Demo · " + titulo,
                "Solicitud ficticia para recorrer la bandeja del responsable.", categoria);
        asignaciones.confirmar(coordinacion, caso.getId(), categoria, responsable.id(), null, null);
        return caso;
    }

    private void resolver(UsuarioAutenticado solicitante, UsuarioAutenticado responsable,
                          UsuarioAutenticado coordinacion, String titulo, LocalDate fechaSolucion) {
        Solicitud caso = solicitudes.crear(solicitante, titulo,
                "Caso ficticio para revisar el aviso de confirmación en la campana.", ACCESO);
        Long id = caso.getId();
        asignaciones.confirmar(coordinacion, id, ACCESO, responsable.id(), null, null);
        solicitudes.cambiarEstado(responsable, id, EstadoSolicitud.EN_PROCESO, null);
        solicitudes.cambiarEstado(responsable, id, EstadoSolicitud.RESUELTA, "Se restableció el acceso de ejemplo.");
        entidad.flush();

        var inicio = fechaSolucion.atTime(9, 0).atZone(BOGOTA).toInstant();
        jdbc.update("UPDATE solicitudes SET fecha_creacion = ? WHERE id = ?", Timestamp.from(inicio), id);
        jdbc.update("UPDATE asignaciones_solicitud SET fecha = ? WHERE solicitud_id = ?",
                Timestamp.from(inicio.plusSeconds(60)), id);
        jdbc.update("""
                UPDATE cambios_estado_solicitud
                SET fecha = CAST(? AS timestamptz) + CASE WHEN estado_nuevo = 'RESUELTA' THEN interval '3 minutes'
                                    ELSE interval '2 minutes' END
                WHERE solicitud_id = ?
                """, Timestamp.from(inicio), id);
        jdbc.update("""
                UPDATE notificaciones_solicitud
                SET fecha = CAST(? AS timestamptz) + CASE tipo WHEN 'SOLUCION_REGISTRADA' THEN interval '3 minutes'
                                          WHEN 'ASIGNADA' THEN interval '1 minute' ELSE interval '0' END
                WHERE solicitud_id = ?
                """, Timestamp.from(inicio), id);
    }

    private static LocalDate haceDiasHabiles(LocalDate fecha, int dias) {
        while (dias > 0) {
            fecha = fecha.minusDays(1);
            if (fecha.getDayOfWeek() != DayOfWeek.SATURDAY && fecha.getDayOfWeek() != DayOfWeek.SUNDAY) {
                dias--;
            }
        }
        return fecha;
    }

    private static byte[] pdf() {
        String contenido = "BT /F1 16 Tf 72 720 Td (Certificado ficticio - Lualmara Solutions) Tj ET\n";
        String[] objetos = {
                "<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] "
                        + "/Resources << /Font << /F1 5 0 R >> >> /Contents 4 0 R >>",
                "<< /Length " + contenido.length() + " >>\nstream\n" + contenido + "endstream",
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"
        };
        var pdf = new StringBuilder("%PDF-1.4\n");
        var referencias = new StringBuilder("xref\n0 6\n0000000000 65535 f \n");
        for (int i = 0; i < objetos.length; i++) {
            referencias.append(String.format(Locale.ROOT, "%010d 00000 n \n", pdf.length()));
            pdf.append(i + 1).append(" 0 obj\n").append(objetos[i]).append("\nendobj\n");
        }
        int inicioReferencias = pdf.length();
        pdf.append(referencias).append("trailer\n<< /Root 1 0 R /Size 6 >>\nstartxref\n")
                .append(inicioReferencias).append("\n%%EOF\n");
        return pdf.toString().getBytes(StandardCharsets.US_ASCII);
    }

    private record Especialista(String categoria, String usuario, String nombre, String clave, String titulo) {
    }

    private record Archivo(String nombre, String tipo, byte[] contenido) implements MultipartFile {
        @Override public String getName() { return "archivo"; }
        @Override public String getOriginalFilename() { return nombre; }
        @Override public String getContentType() { return tipo; }
        @Override public boolean isEmpty() { return contenido.length == 0; }
        @Override public long getSize() { return contenido.length; }
        @Override public byte[] getBytes() { return contenido; }
        @Override public InputStream getInputStream() { return new ByteArrayInputStream(contenido); }
        @Override public void transferTo(File destino) throws IOException { Files.write(destino.toPath(), contenido); }
    }
}
