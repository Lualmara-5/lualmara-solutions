package com.lualmara.solutions.service;

import com.lualmara.solutions.dto.PaginaNotificacionesResponse;
import com.lualmara.solutions.dto.PaginaNotificacionesResponse.Notificacion;
import com.lualmara.solutions.identidad.Rol;
import com.lualmara.solutions.identidad.UsuarioAutenticado;
import com.lualmara.solutions.model.Solicitud;
import com.lualmara.solutions.model.TipoNotificacion;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static com.lualmara.solutions.model.TipoNotificacion.ADJUNTO_NUEVO;
import static com.lualmara.solutions.model.TipoNotificacion.COMENTARIO_NUEVO;

@Service
public class NotificacionesService {

    private static final String ALCANCE = """
            n.solicitud_id = s.id AND n.destinatario_id = :usuario
            AND (:coordina OR (:trabaja AND s.solicitante_id = :usuario)
                OR (:responde AND s.responsable_id = :usuario))
            AND (n.revision_resolucion IS NULL
                OR (s.estado = 'RESUELTA' AND s.revision_resolucion = n.revision_resolucion))
            """;

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate consultas;

    public NotificacionesService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.consultas = new NamedParameterJdbcTemplate(jdbc);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public PaginaNotificacionesResponse listar(UsuarioAutenticado usuario, int pagina, int tamano) {
        var parametros = alcance(usuario).addValue("limite", tamano).addValue("desplazamiento", (long) pagina * tamano);
        var contadores = consultas.queryForObject("""
                SELECT count(*) AS total, count(*) FILTER (WHERE n.leida_en IS NULL) AS no_leidas
                FROM notificaciones_solicitud n, solicitudes s WHERE
                """ + ALCANCE, parametros, (fila, indice) ->
                new Contadores(fila.getLong("total"), fila.getLong("no_leidas")));
        var contenido = consultas.query("""
                SELECT n.id, n.solicitud_id, n.tipo, n.fecha, n.leida_en IS NOT NULL AS leida, n.cantidad
                FROM notificaciones_solicitud n, solicitudes s WHERE
                """ + ALCANCE + """
                ORDER BY n.fecha DESC, n.id DESC LIMIT :limite OFFSET :desplazamiento
                """, parametros, (fila, indice) -> new Notificacion(fila.getLong("id"), fila.getLong("solicitud_id"),
                TipoNotificacion.valueOf(fila.getString("tipo")), fila.getTimestamp("fecha").toInstant(),
                fila.getBoolean("leida"), fila.getInt("cantidad")));
        return new PaginaNotificacionesResponse(contenido, contadores.noLeidas(), contadores.total(), pagina, tamano);
    }

    public void marcarLeida(UsuarioAutenticado usuario, Long id) {
        int filas = consultas.update("""
                UPDATE notificaciones_solicitud n SET leida_en = coalesce(n.leida_en, clock_timestamp())
                FROM solicitudes s WHERE n.id = :id AND
                """ + ALCANCE, alcance(usuario).addValue("id", id));
        if (filas == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "La notificación no está disponible.");
        }
    }

    public void marcarTodasLeidas(UsuarioAutenticado usuario) {
        consultas.update("""
                UPDATE notificaciones_solicitud n SET leida_en = clock_timestamp()
                FROM solicitudes s WHERE n.leida_en IS NULL AND
                """ + ALCANCE, alcance(usuario));
    }

    void avisarCoordinacion(Solicitud solicitud, UsuarioAutenticado autor, TipoNotificacion tipo) {
        jdbc.update("""
                INSERT INTO notificaciones_solicitud (solicitud_id, destinatario_id, tipo)
                SELECT ?, cuenta_id, ? FROM cuenta_roles WHERE rol = 'COORDINADOR' AND cuenta_id <> ?
                """, solicitud.getId(), tipo.name(), autor.id());
    }

    void avisarParticipantes(Solicitud solicitud, UsuarioAutenticado autor, TipoNotificacion tipo) {
        avisarSolicitante(solicitud, autor, tipo);
        avisarResponsable(solicitud, autor, tipo);
    }

    void avisarSolicitante(Solicitud solicitud, UsuarioAutenticado autor, TipoNotificacion tipo) {
        avisar(solicitud.getId(), autor.id(), solicitud.getSolicitanteId(), tipo);
    }

    void avisarResponsable(Solicitud solicitud, UsuarioAutenticado autor, TipoNotificacion tipo) {
        avisar(solicitud.getId(), autor.id(), solicitud.getResponsableId(), tipo);
    }

    private void avisar(Long solicitudId, Long autorId, Long destinatarioId, TipoNotificacion tipo) {
        if (destinatarioId == null || destinatarioId.equals(autorId)) {
            return;
        }
        // La operación que genera el aviso ya tiene bloqueada la solicitud.
        if ((tipo == COMENTARIO_NUEVO || tipo == ADJUNTO_NUEVO) && agruparActividad(solicitudId, destinatarioId)) {
            return;
        }
        jdbc.update("""
                INSERT INTO notificaciones_solicitud (solicitud_id, destinatario_id, tipo) VALUES (?, ?, ?)
                """, solicitudId, destinatarioId, tipo.name());
    }

    private boolean agruparActividad(Long solicitudId, Long destinatarioId) {
        return jdbc.update("""
                UPDATE notificaciones_solicitud
                SET tipo = 'ACTIVIDAD_NUEVA', cantidad = cantidad + 1, fecha = clock_timestamp()
                WHERE id = (
                    SELECT id FROM notificaciones_solicitud
                    WHERE solicitud_id = ? AND destinatario_id = ?
                    ORDER BY id DESC LIMIT 1
                )
                AND tipo IN ('COMENTARIO_NUEVO', 'ADJUNTO_NUEVO', 'ACTIVIDAD_NUEVA')
                AND leida_en IS NULL AND fecha >= clock_timestamp() - interval '5 minutes'
                """, solicitudId, destinatarioId) > 0;
    }

    private static MapSqlParameterSource alcance(UsuarioAutenticado usuario) {
        return new MapSqlParameterSource("usuario", usuario.id())
                .addValue("coordina", usuario.tiene(Rol.COORDINADOR))
                .addValue("trabaja", usuario.tiene(Rol.TRABAJADOR))
                .addValue("responde", usuario.tiene(Rol.RESPONSABLE));
    }

    private record Contadores(long total, long noLeidas) {
    }
}
