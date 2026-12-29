package com.lualmara.solutions.service;

import com.lualmara.solutions.dto.ReduccionCapacidadResponse;
import com.lualmara.solutions.exception.ConflictoSolicitudException;
import com.lualmara.solutions.exception.SolicitudNoEncontradaException;
import com.lualmara.solutions.identidad.Cuentas;
import com.lualmara.solutions.identidad.Rol;
import com.lualmara.solutions.identidad.UsuarioAutenticado;
import com.lualmara.solutions.model.EstadoSolicitud;
import com.lualmara.solutions.model.Solicitud;
import com.lualmara.solutions.model.TipoNotificacion;
import com.lualmara.solutions.repository.SolicitudRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class CapacidadService {

    private final SolicitudRepository solicitudes;
    private final Cuentas cuentas;
    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate consultas;
    private final NotificacionesService notificaciones;

    public CapacidadService(SolicitudRepository solicitudes, Cuentas cuentas, JdbcTemplate jdbc,
                            NotificacionesService notificaciones) {
        this.solicitudes = solicitudes;
        this.cuentas = cuentas;
        this.jdbc = jdbc;
        this.consultas = new NamedParameterJdbcTemplate(jdbc);
        this.notificaciones = notificaciones;
    }

    @Transactional
    public Solicitud pedir(UsuarioAutenticado responsable, Long solicitudId, int limite, String motivo) {
        Solicitud solicitud = buscarParaModificar(responsable, solicitudId);
        if (!SolicitudService.puedeCambiarEstado(responsable, solicitud)) {
            throw new AccessDeniedException("Solo el responsable asignado puede pedir una reducción.");
        }
        if (solicitud.getEstado() != EstadoSolicitud.EN_PROCESO) {
            throw new ConflictoSolicitudException("La solicitud debe estar en proceso para pedir una reducción.");
        }
        cuentas.bloquearCuentaParaCambiarCarga(responsable.id());
        if (Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM reducciones_capacidad WHERE responsable_id = ? AND finalizada_en IS NULL
                )
                """, Boolean.class, responsable.id()))) {
            throw new ConflictoSolicitudException("Ya tienes una reducción pendiente o en vigor.");
        }
        jdbc.update("""
                INSERT INTO reducciones_capacidad (solicitud_id, responsable_id, limite, motivo)
                VALUES (?, ?, ?, ?)
                """, solicitudId, responsable.id(), limite, motivo.strip());
        notificaciones.avisarCoordinacion(solicitud, responsable, TipoNotificacion.REDUCCION_SOLICITADA);
        return solicitud;
    }

    @Transactional
    public Solicitud decidir(UsuarioAutenticado coordinador, Long solicitudId, Long reduccionId, boolean aprobada) {
        if (!coordinador.tiene(Rol.COORDINADOR)) {
            throw new AccessDeniedException("Solo coordinación puede decidir sobre una reducción.");
        }
        Solicitud solicitud = buscarParaModificar(coordinador, solicitudId);
        Long responsableId = solicitud.getResponsableId();
        if (coordinador.id().equals(responsableId)) {
            throw new AccessDeniedException("Otra persona de coordinación debe decidir sobre tu reducción.");
        }
        if (solicitud.getEstado() != EstadoSolicitud.EN_PROCESO || responsableId == null) {
            throw new ConflictoSolicitudException("La solicitud ya no tiene una reducción pendiente.");
        }
        cuentas.bloquearCuentaParaCambiarCarga(responsableId);
        int actualizadas = jdbc.update("""
                UPDATE reducciones_capacidad
                SET aprobada = ?, decidida_por = ?, decidida_en = clock_timestamp(),
                    finalizada_por = CASE WHEN ? THEN NULL ELSE ? END,
                    finalizada_en = CASE WHEN ? THEN NULL ELSE clock_timestamp() END
                WHERE id = ? AND solicitud_id = ? AND responsable_id = ?
                  AND aprobada IS NULL AND finalizada_en IS NULL
                """, aprobada, coordinador.id(), aprobada, coordinador.id(), aprobada,
                reduccionId, solicitudId, responsableId);
        if (actualizadas == 0) {
            throw new ConflictoSolicitudException("La petición de reducción ya cambió. Actualiza el detalle.");
        }
        notificaciones.avisarResponsable(solicitud, coordinador,
                aprobada ? TipoNotificacion.REDUCCION_APROBADA : TipoNotificacion.REDUCCION_RECHAZADA);
        return solicitud;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void finalizar(Long solicitudId, Long autorId) {
        jdbc.update("""
                UPDATE reducciones_capacidad SET finalizada_en = clock_timestamp(), finalizada_por = ?
                WHERE solicitud_id = ? AND finalizada_en IS NULL
                """, autorId, solicitudId);
    }

    public Map<Long, ReduccionCapacidadResponse> vigentes(Set<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return consultas.query("""
                SELECT solicitud_id, id, limite, motivo, aprobada
                FROM reducciones_capacidad WHERE solicitud_id IN (:ids) AND finalizada_en IS NULL
                """, Map.of("ids", ids), (fila, n) -> Map.entry(fila.getLong("solicitud_id"),
                new ReduccionCapacidadResponse(fila.getLong("id"), fila.getInt("limite"),
                        fila.getString("motivo"), fila.getBoolean("aprobada")))).stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private Solicitud buscarParaModificar(UsuarioAutenticado usuario, Long id) {
        return solicitudes.findForUpdateById(id).filter(actual -> SolicitudService.puedeVer(usuario, actual))
                .orElseThrow(() -> new SolicitudNoEncontradaException(id));
    }
}
