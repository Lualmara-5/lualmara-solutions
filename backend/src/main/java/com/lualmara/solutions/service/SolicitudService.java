package com.lualmara.solutions.service;

import com.lualmara.solutions.dto.BandejaCoordinacionResponse;
import com.lualmara.solutions.dto.EventoSolicitudResponse;
import com.lualmara.solutions.dto.ResultadoBusquedaSolicitud;
import com.lualmara.solutions.exception.ConflictoSolicitudException;
import com.lualmara.solutions.exception.SolicitudNoEncontradaException;
import com.lualmara.solutions.identidad.Rol;
import com.lualmara.solutions.identidad.Cuentas;
import com.lualmara.solutions.identidad.ResponsableResumen;
import com.lualmara.solutions.identidad.UsuarioAutenticado;
import com.lualmara.solutions.model.AmbitoSolicitudes;
import com.lualmara.solutions.model.CategoriaSolicitud;
import com.lualmara.solutions.model.EstadoSolicitud;
import com.lualmara.solutions.model.HitoHistorial;
import com.lualmara.solutions.model.MotivoCancelacion;
import com.lualmara.solutions.model.PrioridadSolicitud;
import com.lualmara.solutions.model.Solicitud;
import com.lualmara.solutions.model.TipoNotificacion;
import com.lualmara.solutions.repository.SolicitudRepository;
import com.lualmara.solutions.repository.CategoriaSolicitudRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

@Service
public class SolicitudService {

    private static final String SIN_CATEGORIA = "SIN_CATEGORIA";

    private final SolicitudRepository repositorio;
    private final CategoriaSolicitudRepository categorias;
    private final JdbcTemplate jdbc;
    private final CapacidadService capacidad;
    private final Cuentas cuentas;
    private final NotificacionesService notificaciones;

    public SolicitudService(SolicitudRepository repositorio, CategoriaSolicitudRepository categorias, JdbcTemplate jdbc,
                            CapacidadService capacidad, Cuentas cuentas, NotificacionesService notificaciones) {
        this.repositorio = repositorio;
        this.categorias = categorias;
        this.jdbc = jdbc;
        this.capacidad = capacidad;
        this.cuentas = cuentas;
        this.notificaciones = notificaciones;
    }

    @Transactional
    public Solicitud crear(UsuarioAutenticado usuario, String titulo, String descripcion, String codigoCategoria) {
        exigirRol(usuario, Rol.TRABAJADOR);
        Solicitud solicitud = repositorio.save(new Solicitud(titulo, descripcion, usuario.id(), buscarCategoria(codigoCategoria)));
        notificaciones.avisarCoordinacion(solicitud, usuario, TipoNotificacion.SOLICITUD_CREADA);
        return solicitud;
    }

    public Optional<Solicitud> buscarPorId(UsuarioAutenticado usuario, Long id) {
        return repositorio.findById(id).filter(solicitud -> puedeVer(usuario, solicitud));
    }

    @Transactional(readOnly = true)
    public Page<Solicitud> listar(
            UsuarioAutenticado usuario, AmbitoSolicitudes ambito, EstadoSolicitud estado,
            String codigoCategoria, PrioridadSolicitud prioridad, boolean prioridadPrimero,
            FiltrosCoordinacion filtros, Pageable paginacion
    ) {
        exigirRol(usuario, ambito.rol());
        if (ambito != AmbitoSolicitudes.TODAS && !filtros.equals(FiltrosCoordinacion.VACIOS)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Estos filtros están disponibles en Todas las solicitudes.");
        }
        if (prioridadPrimero && ambito != AmbitoSolicitudes.TODAS && ambito != AmbitoSolicitudes.ASIGNADAS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El orden por prioridad está disponible en Todas las solicitudes y Solicitudes asignadas.");
        }
        boolean sinCategoria = SIN_CATEGORIA.equals(codigoCategoria);
        CategoriaSolicitud categoria = codigoCategoria == null || sinCategoria ? null : buscarCategoria(codigoCategoria);
        Long solicitanteId = ambito == AmbitoSolicitudes.PROPIAS ? usuario.id() : null;
        Long responsableId = ambito == AmbitoSolicitudes.ASIGNADAS ? Long.valueOf(usuario.id()) : filtros.responsableId();
        boolean pendientesAsignacion = ambito == AmbitoSolicitudes.PENDIENTES_ASIGNACION;
        return repositorio.buscarFiltradas(solicitanteId, responsableId,
                pendientesAsignacion ? EstadoSolicitud.PENDIENTE : estado, categoria,
                sinCategoria, pendientesAsignacion || filtros.sinResponsable(), filtros.reasignacionPendiente(),
                filtros.idBuscado(), filtros.texto(), filtros.desde(), filtros.hastaExclusiva(),
                filtros.hito() == null ? null : filtros.hito().name(), filtros.hitoDesde(), filtros.hitoHastaExclusiva(),
                prioridad, prioridadPrimero, paginacion);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Page<ResultadoBusquedaSolicitud> buscar(UsuarioAutenticado usuario, String q, Pageable paginacion) {
        var consulta = Consulta.de(q);
        if (consulta.id() == null && consulta.texto().isEmpty()) {
            return Page.empty(paginacion);
        }
        return repositorio.buscarVisibles(usuario.id(), usuario.tiene(Rol.COORDINADOR), usuario.tiene(Rol.TRABAJADOR),
                usuario.tiene(Rol.RESPONSABLE), consulta.id(), consulta.texto(), paginacion);
    }

    private record Consulta(Long id, String texto) {
        private static Consulta de(String q) {
            String texto = q == null ? "" : q.strip();
            if (texto.length() > 200) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La búsqueda admite hasta 200 caracteres.");
            }
            if (texto.matches("#?[0-9]+")) {
                try {
                    return new Consulta(Long.valueOf(texto.startsWith("#") ? texto.substring(1) : texto), "");
                } catch (NumberFormatException ex) {
                    return new Consulta(0L, "");
                }
            }
            texto = Normalizer.normalize(texto.toLowerCase(Locale.ROOT), Normalizer.Form.NFC)
                    .replace('á', 'a').replace('é', 'e').replace('í', 'i').replace('ó', 'o')
                    .replace('ú', 'u').replace('ü', 'u');
            return new Consulta(null, texto);
        }
    }

    public record FiltrosCoordinacion(
            Long responsableId, boolean sinResponsable, boolean reasignacionPendiente,
            Long idBuscado, String texto, Instant desde, Instant hastaExclusiva, boolean antiguasPrimero,
            HitoHistorial hito, Instant hitoDesde, Instant hitoHastaExclusiva
    ) {
        private static final FiltrosCoordinacion VACIOS =
                new FiltrosCoordinacion(null, false, false, null, "", null, null, false, null, null, null);

        public static FiltrosCoordinacion de(String q, String responsable, boolean reasignacionPendiente,
                                           LocalDate desde, LocalDate hasta, boolean antiguasPrimero,
                                           HitoHistorial hito, LocalDate hitoDesde, LocalDate hitoHasta) {
            validarFechas(desde, hasta);
            if (hito == null ? hitoDesde != null || hitoHasta != null : hitoDesde == null || hitoHasta == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica el hito y las dos fechas de su período.");
            }
            validarFechas(hitoDesde, hitoHasta);
            var consulta = Consulta.de(q);
            boolean sinResponsable = "SIN_RESPONSABLE".equals(responsable);
            Long responsableId = null;
            if (responsable != null && !sinResponsable) {
                try {
                    responsableId = Long.valueOf(responsable);
                    if (responsableId <= 0) {
                        throw new NumberFormatException();
                    }
                } catch (NumberFormatException ex) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El responsable indicado no es válido.");
                }
            }
            return new FiltrosCoordinacion(responsableId, sinResponsable, reasignacionPendiente, consulta.id(), consulta.texto(),
                    inicioUtc(desde), finExclusivoUtc(hasta), antiguasPrimero,
                    hito, inicioUtc(hitoDesde), finExclusivoUtc(hitoHasta));
        }

        private static void validarFechas(LocalDate desde, LocalDate hasta) {
            if ((desde != null && (desde.getYear() < 1 || desde.getYear() > 9999)) ||
                    (hasta != null && (hasta.getYear() < 1 || hasta.getYear() > 9999))) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Usa fechas con año de cuatro dígitos.");
            }
            if (desde != null && hasta != null && hasta.isBefore(desde)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha final debe ser igual o posterior a la inicial.");
            }
        }

        private static Instant inicioUtc(LocalDate fecha) {
            return fecha == null ? null : fecha.atStartOfDay().toInstant(ZoneOffset.UTC);
        }

        private static Instant finExclusivoUtc(LocalDate fecha) {
            return fecha == null ? null : inicioUtc(fecha.plusDays(1));
        }
    }

    @Transactional(readOnly = true)
    public BandejaCoordinacionResponse bandejaCoordinacion(UsuarioAutenticado usuario) {
        exigirRol(usuario, Rol.COORDINADOR);
        var pendientes = jdbc.queryForObject("""
                SELECT count(*) FILTER (WHERE estado = 'PENDIENTE' AND responsable_id IS NULL) AS por_asignar,
                       count(*) FILTER (WHERE reasignacion_pendiente_id IS NOT NULL) AS reasignaciones,
                       count(*) FILTER (WHERE estado = 'RESUELTA') AS por_confirmar
                FROM solicitudes
                """, (fila, n) -> new BandejaCoordinacionResponse.Pendientes(
                fila.getLong("por_asignar"), fila.getLong("reasignaciones"), fila.getLong("por_confirmar")));
        var responsables = cuentas.responsablesPorId(repositorio.responsablesDeSolicitudes()).values().stream()
                .sorted(Comparator.comparing(ResponsableResumen::nombre, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(ResponsableResumen::id))
                .toList();
        return new BandejaCoordinacionResponse(pendientes, responsables);
    }

    @Transactional
    public Solicitud editar(UsuarioAutenticado usuario, Long id, String titulo, String descripcion, String codigoCategoria) {
        exigirRol(usuario, Rol.TRABAJADOR);
        Solicitud solicitud = buscarParaModificar(usuario, id);
        if (!puedeEditar(usuario, solicitud)) {
            throw new AccessDeniedException("Solo el solicitante puede editar esta solicitud.");
        }
        solicitud.editar(titulo, descripcion, codigoCategoria == null ? null : buscarCategoria(codigoCategoria));
        return solicitud;
    }

    @Transactional
    public Solicitud cancelar(UsuarioAutenticado usuario, Long id, MotivoCancelacion motivo,
                               String justificacion, Long originalId) {
        exigirRol(usuario, Rol.COORDINADOR);
        if ((motivo == MotivoCancelacion.DUPLICADA) != (originalId != null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Indica la solicitud original únicamente cuando el motivo sea Duplicada.");
        }
        if (id.equals(originalId)) {
            throw new ConflictoSolicitudException("Una solicitud no puede ser duplicada de sí misma.");
        }

        // Las dos solicitudes se bloquean en orden de ID para serializar vínculos y cancelaciones.
        Solicitud original = originalId != null && originalId < id ? buscarParaModificar(usuario, originalId) : null;
        Solicitud solicitud = buscarParaModificar(usuario, id);
        if (originalId != null && original == null) {
            original = buscarParaModificar(usuario, originalId);
        }
        if (original != null) {
            if (original.getEstado() == EstadoSolicitud.CANCELADA) {
                throw new ConflictoSolicitudException("La solicitud original debe estar vigente o cerrada.");
            }
            if (solicitud.getSolicitanteId() == null || !solicitud.getSolicitanteId().equals(original.getSolicitanteId())) {
                throw new ConflictoSolicitudException("La solicitud original debe pertenecer al mismo solicitante registrado.");
            }
        }
        if (Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM cancelaciones_solicitud WHERE solicitud_original_id = ?)
                """, Boolean.class, id))) {
            throw new ConflictoSolicitudException("La solicitud tiene duplicadas vinculadas y debe conservarse como original.");
        }

        EstadoSolicitud anterior = solicitud.getEstado();
        solicitud.cancelar();
        if (solicitud.getResponsableId() != null) {
            cuentas.bloquearCuentaParaCambiarCarga(solicitud.getResponsableId());
        }
        finalizarReasignacionPendiente(solicitud, usuario.id());
        capacidad.finalizar(id, usuario.id());
        jdbc.update("""
                INSERT INTO cancelaciones_solicitud
                    (solicitud_id, autor_id, estado_anterior, motivo, justificacion, solicitud_original_id)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, usuario.id(), anterior.name(), motivo.name(), justificacion.strip(), originalId);
        notificaciones.avisarParticipantes(solicitud, usuario, TipoNotificacion.CANCELADA);
        return solicitud;
    }

    @Transactional
    public Solicitud cambiarEstado(UsuarioAutenticado usuario, Long id, EstadoSolicitud estado, String solucion) {
        exigirRol(usuario, Rol.RESPONSABLE);
        Solicitud solicitud = buscarParaModificar(usuario, id);
        if (!puedeCambiarEstado(usuario, solicitud)) {
            throw new AccessDeniedException("Solo el responsable asignado puede cambiar el estado.");
        }
        EstadoSolicitud anterior = solicitud.getEstado();
        if (estado == EstadoSolicitud.CERRADA || estado == EstadoSolicitud.REABIERTA) {
            throw new AccessDeniedException("Solo el solicitante puede decidir sobre la solución.");
        }
        if (estado == EstadoSolicitud.CANCELADA) {
            throw new AccessDeniedException("La cancelación requiere la operación de coordinación.");
        }
        String texto = solucion == null ? null : solucion.strip();
        if (estado != EstadoSolicitud.RESUELTA && solucion != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La solución solo se registra al resolver.");
        }
        if (anterior == estado) {
            if (texto != null && !Objects.equals(texto, jdbc.query("""
                    SELECT solucion FROM cambios_estado_solicitud
                    WHERE solicitud_id = ? AND estado_nuevo = 'RESUELTA'
                    ORDER BY id DESC LIMIT 1
                    """, (fila, n) -> fila.getString("solucion"), id).stream().findFirst().orElse(null))) {
                throw new ConflictoSolicitudException("La solicitud ya tiene una resolución registrada.");
            }
            return solicitud;
        }
        if (anterior == EstadoSolicitud.EN_PROCESO && estado == EstadoSolicitud.RESUELTA
                && (texto == null || texto.isBlank() || texto.length() > Solicitud.LONGITUD_MAXIMA_DESCRIPCION)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escribe una solución de hasta 4000 caracteres.");
        }
        solicitud.cambiarEstado(estado);
        if (estado == EstadoSolicitud.RESUELTA) {
            capacidad.finalizar(id, usuario.id());
            finalizarReasignacionPendiente(solicitud, usuario.id());
        }
        registrarCambio(id, usuario.id(), anterior, estado, texto, null);
        if (estado == EstadoSolicitud.RESUELTA) {
            notificaciones.avisarSolicitante(solicitud, usuario, TipoNotificacion.SOLUCION_REGISTRADA);
        }
        return solicitud;
    }

    private void finalizarReasignacionPendiente(Solicitud solicitud, Long autorId) {
        if (solicitud.getReasignacionPendienteId() != null) {
            jdbc.update("""
                    UPDATE reasignaciones_solicitud SET finalizada_por_id = ?, fecha_fin = clock_timestamp()
                    WHERE id = ?
                    """, autorId, solicitud.getReasignacionPendienteId());
            solicitud.cancelarReasignacion();
        }
    }

    @Transactional
    public Solicitud decidirResolucion(UsuarioAutenticado usuario, Long id, EstadoSolicitud estado,
                                       int revisionResolucion, String motivo) {
        exigirRol(usuario, Rol.TRABAJADOR);
        Solicitud solicitud = buscarParaModificar(usuario, id);
        if (!puedeEditar(usuario, solicitud)) {
            throw new AccessDeniedException("Solo el solicitante puede decidir sobre la solución.");
        }
        if (solicitud.getEstado() != EstadoSolicitud.RESUELTA || solicitud.getRevisionResolucion() != revisionResolucion) {
            throw new ConflictoSolicitudException("La solución pendiente cambió. Revisa la actividad de la solicitud.");
        }
        String texto = motivo == null ? null : motivo.strip();
        switch (estado) {
            case REABIERTA -> {
                if (texto == null || texto.isBlank() || texto.length() > Solicitud.LONGITUD_MAXIMA_DESCRIPCION) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escribe un motivo de hasta 4000 caracteres.");
                }
                if (solicitud.getResponsableId() == null) {
                    throw new ConflictoSolicitudException("La solicitud no tiene un responsable que pueda retomar la atención.");
                }
                cuentas.bloquearCuentaParaCambiarCarga(solicitud.getResponsableId());
            }
            case CERRADA -> {
                if (texto != null) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El motivo solo se registra al reabrir.");
                }
            }
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La decisión debe ser CERRADA o REABIERTA.");
        }
        solicitud.cambiarEstado(estado);
        registrarCambio(id, usuario.id(), EstadoSolicitud.RESUELTA, estado, null, texto);
        notificaciones.avisarResponsable(solicitud, usuario,
                estado == EstadoSolicitud.REABIERTA ? TipoNotificacion.REABIERTA : TipoNotificacion.CERRADA);
        return solicitud;
    }

    private void registrarCambio(Long id, Long autor, EstadoSolicitud anterior, EstadoSolicitud estado,
                                 String solucion, String motivo) {
        jdbc.update("""
                INSERT INTO cambios_estado_solicitud
                    (solicitud_id, autor_id, estado_anterior, estado_nuevo, solucion, motivo)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, autor, anterior.name(), estado.name(), solucion, motivo);
    }

    @Transactional
    public void comentar(UsuarioAutenticado usuario, Long id, String mensaje) {
        Solicitud solicitud = buscarParaModificar(usuario, id);
        if (!puedeEditar(usuario, solicitud) && !puedeCambiarEstado(usuario, solicitud)) {
            throw new AccessDeniedException("Solo el solicitante y el responsable asignado pueden comentar.");
        }
        if (solicitud.getEstado() != EstadoSolicitud.EN_PROCESO) {
            throw new ConflictoSolicitudException("Solo se puede comentar mientras la solicitud está en proceso.");
        }
        jdbc.update("INSERT INTO comentarios_solicitud (solicitud_id, autor_id, mensaje) VALUES (?, ?, ?)",
                id, usuario.id(), mensaje.strip());
        notificaciones.avisarParticipantes(solicitud, usuario, TipoNotificacion.COMENTARIO_NUEVO);
    }

    @Transactional(readOnly = true)
    public List<EventoSolicitudResponse> historial(UsuarioAutenticado usuario, Long id) {
        buscarPorId(usuario, id).orElseThrow(() -> new SolicitudNoEncontradaException(id));
        return jdbc.query("""
                SELECT evento.*, autor.nombre AS autor, cancelacion.motivo AS motivo_cancelacion,
                       original.id AS original_id, original.solicitante_id AS original_solicitante_id,
                       original.responsable_id AS original_responsable_id,
                       prioridad.prioridad_anterior, prioridad.prioridad_nueva, adjunto.nombre AS adjunto_nombre
                FROM (
                    SELECT a.id, 'ASIGNACION' AS tipo, a.fecha, a.autor_id, null AS mensaje,
                           'PENDIENTE' AS estado_anterior, 'ASIGNADA' AS estado_nuevo,
                           responsable.nombre AS responsable, anterior.nombre AS categoria_anterior,
                           asignada.nombre AS categoria_asignada, null AS responsable_anterior
                    FROM asignaciones_solicitud a
                    JOIN cuentas responsable ON responsable.id = a.responsable_id
                    JOIN categorias_solicitud asignada ON asignada.codigo = a.categoria_asignada
                    LEFT JOIN categorias_solicitud anterior ON anterior.codigo = a.categoria_anterior
                    WHERE a.solicitud_id = ?
                    UNION ALL
                    SELECT e.id, 'ESTADO', e.fecha, e.autor_id, coalesce(e.solucion, e.motivo), e.estado_anterior, e.estado_nuevo,
                           null, null, null, null
                    FROM cambios_estado_solicitud e WHERE e.solicitud_id = ?
                    UNION ALL
                    SELECT c.id, 'COMENTARIO', c.fecha, c.autor_id, c.mensaje, null, null, null, null, null, null
                    FROM comentarios_solicitud c WHERE c.solicitud_id = ?
                    UNION ALL
                    SELECT r.id, 'PETICION_REASIGNACION', r.fecha_solicitud, r.responsable_anterior_id,
                           r.motivo, null, null, null, null, null, null
                    FROM reasignaciones_solicitud r WHERE r.solicitud_id = ?
                    UNION ALL
                    SELECT r.id, CASE WHEN nuevo.id IS NULL THEN 'REASIGNACION_CANCELADA' ELSE 'REASIGNACION' END,
                           r.fecha_fin, r.finalizada_por_id, null, null, null, nuevo.nombre, null, null, anterior.nombre
                    FROM reasignaciones_solicitud r
                    JOIN cuentas anterior ON anterior.id = r.responsable_anterior_id
                    LEFT JOIN cuentas nuevo ON nuevo.id = r.responsable_nuevo_id
                    WHERE r.solicitud_id = ? AND r.fecha_fin IS NOT NULL
                    UNION ALL
                    SELECT r.id, 'PETICION_CAPACIDAD', r.solicitada_en, r.responsable_id,
                           r.motivo, null, null, null, null, null, null
                    FROM reducciones_capacidad r WHERE r.solicitud_id = ?
                    UNION ALL
                    SELECT r.id, CASE WHEN r.aprobada THEN 'CAPACIDAD_APROBADA' ELSE 'CAPACIDAD_RECHAZADA' END,
                           r.decidida_en, r.decidida_por, CAST(r.limite AS text), null, null, null, null, null, null
                    FROM reducciones_capacidad r WHERE r.solicitud_id = ? AND r.decidida_en IS NOT NULL
                    UNION ALL
                    SELECT r.id, 'CAPACIDAD_FINALIZADA', r.finalizada_en, r.finalizada_por,
                           null, null, null, null, null, null, null
                    FROM reducciones_capacidad r
                    WHERE r.solicitud_id = ? AND r.finalizada_en IS NOT NULL AND r.aprobada IS DISTINCT FROM FALSE
                    UNION ALL
                    SELECT c.solicitud_id, 'CANCELACION', c.fecha, c.autor_id, c.justificacion,
                           c.estado_anterior, 'CANCELADA', null, null, null, null
                    FROM cancelaciones_solicitud c WHERE c.solicitud_id = ?
                    UNION ALL
                    SELECT p.id, 'CAMBIO_PRIORIDAD', p.fecha, p.autor_id, p.motivo,
                           null, null, null, null, null, null
                    FROM cambios_prioridad_solicitud p WHERE p.solicitud_id = ?
                    UNION ALL
                    SELECT a.id, 'ADJUNTO_SUBIDO', a.fecha, a.autor_id, null, null, null, null, null, null, null
                    FROM adjuntos_solicitud a WHERE a.solicitud_id = ?
                    UNION ALL
                    SELECT a.id, 'ADJUNTO_RETIRADO', a.retirado_en, a.retirado_por_id, a.motivo_retiro,
                           null, null, null, null, null, null
                    FROM adjuntos_solicitud a WHERE a.solicitud_id = ? AND a.retirado_en IS NOT NULL
                ) evento
                JOIN cuentas autor ON autor.id = evento.autor_id
                LEFT JOIN cancelaciones_solicitud cancelacion ON evento.tipo = 'CANCELACION'
                    AND cancelacion.solicitud_id = evento.id
                LEFT JOIN solicitudes original ON original.id = cancelacion.solicitud_original_id
                LEFT JOIN cambios_prioridad_solicitud prioridad ON evento.tipo = 'CAMBIO_PRIORIDAD'
                    AND prioridad.id = evento.id
                LEFT JOIN adjuntos_solicitud adjunto ON evento.tipo IN ('ADJUNTO_SUBIDO', 'ADJUNTO_RETIRADO')
                    AND adjunto.id = evento.id
                ORDER BY evento.fecha, evento.tipo, evento.id
                """, (fila, n) -> {
            var tipo = EventoSolicitudResponse.Tipo.valueOf(fila.getString("tipo"));
            var anterior = fila.getString("estado_anterior");
            var nuevo = fila.getString("estado_nuevo");
            var motivo = fila.getString("motivo_cancelacion");
            var prioridadAnterior = fila.getString("prioridad_anterior");
            var prioridadNueva = fila.getString("prioridad_nueva");
            String originalId = puedeVer(usuario, fila.getObject("original_solicitante_id", Long.class),
                    fila.getObject("original_responsable_id", Long.class)) ? fila.getString("original_id") : null;
            return new EventoSolicitudResponse(tipo.name() + "-" + fila.getLong("id"), tipo,
                    fila.getString("autor"), fila.getTimestamp("fecha").toInstant(), fila.getString("mensaje"),
                    anterior == null ? null : EstadoSolicitud.valueOf(anterior),
                    nuevo == null ? null : EstadoSolicitud.valueOf(nuevo), fila.getString("responsable"),
                    fila.getString("categoria_anterior"), fila.getString("categoria_asignada"),
                    fila.getString("responsable_anterior"), motivo == null ? null : MotivoCancelacion.valueOf(motivo),
                    originalId, prioridadAnterior == null ? null : PrioridadSolicitud.valueOf(prioridadAnterior),
                    prioridadNueva == null ? null : PrioridadSolicitud.valueOf(prioridadNueva), fila.getString("adjunto_nombre"));
        }, id, id, id, id, id, id, id, id, id, id, id, id);
    }

    @Transactional
    public Solicitud cambiarPrioridad(UsuarioAutenticado usuario, Long id, PrioridadSolicitud prioridad, String motivo) {
        exigirRol(usuario, Rol.COORDINADOR);
        Solicitud solicitud = buscarParaModificar(usuario, id);
        registrarCambioPrioridad(usuario, solicitud, prioridad, motivo);
        return solicitud;
    }

    void registrarCambioPrioridad(UsuarioAutenticado coordinador, Solicitud solicitud,
                                  PrioridadSolicitud prioridad, String motivo) {
        PrioridadSolicitud anterior = solicitud.getPrioridad();
        solicitud.cambiarPrioridad(prioridad);
        if (anterior != prioridad) {
            jdbc.update("""
                    INSERT INTO cambios_prioridad_solicitud
                        (solicitud_id, autor_id, prioridad_anterior, prioridad_nueva, motivo)
                    VALUES (?, ?, ?, ?, ?)
                    """, solicitud.getId(), coordinador.id(), anterior.name(), prioridad.name(), motivo.strip());
            if (prioridad.compareTo(anterior) > 0 && prioridad.compareTo(PrioridadSolicitud.ALTA) >= 0) {
                notificaciones.avisarResponsable(solicitud, coordinador, prioridad == PrioridadSolicitud.CRITICA
                        ? TipoNotificacion.PRIORIDAD_CRITICA : TipoNotificacion.PRIORIDAD_ALTA);
            }
        }
    }

    public static boolean puedeComentar(UsuarioAutenticado usuario, Solicitud solicitud) {
        return solicitud.getEstado() == EstadoSolicitud.EN_PROCESO
                && (puedeEditar(usuario, solicitud) || puedeCambiarEstado(usuario, solicitud));
    }

    public static boolean puedeEditar(UsuarioAutenticado usuario, Solicitud solicitud) {
        return usuario.tiene(Rol.TRABAJADOR) && usuario.id().equals(solicitud.getSolicitanteId());
    }

    public static boolean puedeCambiarEstado(UsuarioAutenticado usuario, Solicitud solicitud) {
        return usuario.tiene(Rol.RESPONSABLE) && usuario.id().equals(solicitud.getResponsableId());
    }

    static boolean puedeVer(UsuarioAutenticado usuario, Solicitud solicitud) {
        return puedeVer(usuario, solicitud.getSolicitanteId(), solicitud.getResponsableId());
    }

    private static boolean puedeVer(UsuarioAutenticado usuario, Long solicitanteId, Long responsableId) {
        return usuario.tiene(Rol.COORDINADOR)
                || (usuario.tiene(Rol.TRABAJADOR) && usuario.id().equals(solicitanteId))
                || (usuario.tiene(Rol.RESPONSABLE) && usuario.id().equals(responsableId));
    }

    private static void exigirRol(UsuarioAutenticado usuario, Rol rol) {
        if (!usuario.tiene(rol)) {
            throw new AccessDeniedException("La cuenta no tiene permiso para esta operación.");
        }
    }

    Solicitud buscarParaModificar(UsuarioAutenticado usuario, Long id) {
        return repositorio.findForUpdateById(id)
                .filter(solicitud -> puedeVer(usuario, solicitud))
                .orElseThrow(() -> new SolicitudNoEncontradaException(id));
    }

    CategoriaSolicitud buscarCategoria(String codigo) {
        return categorias.findById(codigo)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "La categoría indicada no existe."));
    }
}
