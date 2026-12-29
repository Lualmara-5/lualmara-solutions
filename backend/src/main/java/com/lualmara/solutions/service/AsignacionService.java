package com.lualmara.solutions.service;

import com.lualmara.solutions.dto.CambiarPrioridadSolicitudRequest;
import com.lualmara.solutions.exception.ConflictoSolicitudException;
import com.lualmara.solutions.exception.SolicitudNoEncontradaException;
import com.lualmara.solutions.identidad.Cuentas;
import com.lualmara.solutions.identidad.CandidatoResponsable;
import com.lualmara.solutions.identidad.Rol;
import com.lualmara.solutions.identidad.UsuarioAutenticado;
import com.lualmara.solutions.model.EstadoSolicitud;
import com.lualmara.solutions.model.Solicitud;
import com.lualmara.solutions.model.TipoNotificacion;
import com.lualmara.solutions.repository.SolicitudRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
public class AsignacionService {

    private final SolicitudRepository repositorio;
    private final SolicitudService solicitudes;
    private final Cuentas cuentas;
    private final JdbcTemplate historial;
    private final CapacidadService capacidad;
    private final NotificacionesService notificaciones;

    public AsignacionService(
            SolicitudRepository repositorio, SolicitudService solicitudes, Cuentas cuentas, JdbcTemplate historial,
            CapacidadService capacidad, NotificacionesService notificaciones
    ) {
        this.repositorio = repositorio;
        this.solicitudes = solicitudes;
        this.cuentas = cuentas;
        this.historial = historial;
        this.capacidad = capacidad;
        this.notificaciones = notificaciones;
    }

    @Transactional(readOnly = true)
    public List<CandidatoResponsable> candidatos(UsuarioAutenticado coordinador, Long id, String codigoCategoria,
                                                   Long reasignacionId) {
        exigirCoordinador(coordinador);
        Solicitud solicitud = repositorio.findById(id).orElseThrow(() -> new SolicitudNoEncontradaException(id));
        comprobarOperacion(solicitud, codigoCategoria, reasignacionId);
        var categoria = solicitudes.buscarCategoria(codigoCategoria);
        return cuentas.candidatos(categoria.getCodigo(), solicitud.getSolicitanteId(), solicitud.getResponsableId());
    }

    @Transactional
    public Solicitud confirmar(UsuarioAutenticado coordinador, Long id, String codigoCategoria, Long responsableId,
                                 Long reasignacionId, CambiarPrioridadSolicitudRequest cambioPrioridad) {
        exigirCoordinador(coordinador);
        Solicitud solicitud = repositorio.findForUpdateById(id)
                .orElseThrow(() -> new SolicitudNoEncontradaException(id));
        comprobarOperacion(solicitud, codigoCategoria, reasignacionId);
        var categoria = solicitudes.buscarCategoria(codigoCategoria);
        if (responsableId.equals(solicitud.getSolicitanteId())) {
            throw new ConflictoSolicitudException("El solicitante no puede atender su propia solicitud.");
        }
        if (responsableId.equals(solicitud.getResponsableId())) {
            throw new ConflictoSolicitudException("Selecciona a otra persona para la reasignación.");
        }
        cuentas.comprobarDisponibilidadParaCategoria(responsableId, categoria.getCodigo());

        if (reasignacionId != null) {
            if (cambioPrioridad != null) {
                throw new ConflictoSolicitudException("Cambia la prioridad desde el detalle antes de reasignar.");
            }
            capacidad.finalizar(id, coordinador.id());
            historial.update("""
                    UPDATE reasignaciones_solicitud
                    SET finalizada_por_id = ?, responsable_nuevo_id = ?, fecha_fin = clock_timestamp()
                    WHERE id = ?
                    """, coordinador.id(), responsableId, reasignacionId);
            solicitud.reasignar(responsableId);
            notificaciones.avisarParticipantes(solicitud, coordinador, TipoNotificacion.REASIGNADA);
            return solicitud;
        }
        var anterior = solicitud.getCategoria();
        solicitud.asignar(categoria, responsableId);
        historial.update("""
                INSERT INTO asignaciones_solicitud
                    (solicitud_id, autor_id, responsable_id, categoria_anterior, categoria_asignada)
                VALUES (?, ?, ?, ?, ?)
                """, id, coordinador.id(), responsableId, anterior == null ? null : anterior.getCodigo(),
                categoria.getCodigo());
        notificaciones.avisarParticipantes(solicitud, coordinador, TipoNotificacion.ASIGNADA);
        if (cambioPrioridad != null) {
            solicitudes.registrarCambioPrioridad(coordinador, solicitud, cambioPrioridad.nivel(), cambioPrioridad.motivo());
        }
        return solicitud;
    }

    @Transactional
    public Solicitud pedirReasignacion(UsuarioAutenticado responsable, Long id, String motivo) {
        Solicitud solicitud = repositorio.findForUpdateById(id)
                .filter(actual -> SolicitudService.puedeVer(responsable, actual))
                .orElseThrow(() -> new SolicitudNoEncontradaException(id));
        if (!SolicitudService.puedeCambiarEstado(responsable, solicitud)) {
            throw new AccessDeniedException("Solo el responsable asignado puede pedir una reasignación.");
        }
        if (!solicitud.admiteReasignacion() || solicitud.getReasignacionPendienteId() != null) {
            throw new ConflictoSolicitudException("La solicitud no admite una nueva petición de reasignación.");
        }
        Long peticion = historial.queryForObject("""
                INSERT INTO reasignaciones_solicitud (solicitud_id, responsable_anterior_id, motivo)
                VALUES (?, ?, ?) RETURNING id
                """, Long.class, id, responsable.id(), motivo.strip());
        solicitud.registrarPeticionReasignacion(peticion);
        notificaciones.avisarCoordinacion(solicitud, responsable, TipoNotificacion.REASIGNACION_SOLICITADA);
        return solicitud;
    }

    private static void exigirCoordinador(UsuarioAutenticado usuario) {
        if (!usuario.tiene(Rol.COORDINADOR)) {
            throw new AccessDeniedException("La asignación de solicitudes requiere el rol COORDINADOR.");
        }
    }

    private static void comprobarOperacion(Solicitud solicitud, String categoria, Long reasignacionId) {
        if (reasignacionId == null) {
            if (solicitud.getEstado() != EstadoSolicitud.PENDIENTE || solicitud.getResponsableId() != null) {
                throw new ConflictoSolicitudException("La solicitud ya no está pendiente de asignación.");
            }
        } else if (!solicitud.admiteReasignacion()
                || !Objects.equals(reasignacionId, solicitud.getReasignacionPendienteId())
                || !solicitud.getCategoria().getCodigo().equals(categoria)) {
            throw new ConflictoSolicitudException("La petición de reasignación cambió. Revisa el detalle y la categoría.");
        }
    }
}
