package com.lualmara.solutions.service;

import com.lualmara.solutions.dto.AdjuntosSolicitudResponse;
import com.lualmara.solutions.dto.AdjuntosSolicitudResponse.Adjunto;
import com.lualmara.solutions.exception.ConflictoSolicitudException;
import com.lualmara.solutions.exception.SolicitudNoEncontradaException;
import com.lualmara.solutions.identidad.Rol;
import com.lualmara.solutions.identidad.UsuarioAutenticado;
import com.lualmara.solutions.model.EstadoSolicitud;
import com.lualmara.solutions.model.Solicitud;
import com.lualmara.solutions.model.TipoAdjunto;
import com.lualmara.solutions.model.TipoNotificacion;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;

@Service
public class AdjuntosSolicitudService {

    private static final int MAXIMO_ADJUNTOS = 5;
    private static final int MAXIMO_BYTES = 10 * 1024 * 1024;
    private static final int MAXIMO_NOMBRE = 200;

    private final SolicitudService solicitudes;
    private final JdbcTemplate jdbc;
    private final NotificacionesService notificaciones;

    public AdjuntosSolicitudService(SolicitudService solicitudes, JdbcTemplate jdbc, NotificacionesService notificaciones) {
        this.solicitudes = solicitudes;
        this.jdbc = jdbc;
        this.notificaciones = notificaciones;
    }

    @Transactional(readOnly = true)
    public AdjuntosSolicitudResponse listar(UsuarioAutenticado usuario, Long solicitudId) {
        Solicitud solicitud = buscarVisible(usuario, solicitudId);
        var archivos = jdbc.query("""
                SELECT a.id, a.nombre, a.tamano, a.autor_id, autor.nombre AS autor, a.fecha
                FROM adjuntos_solicitud a
                JOIN cuentas autor ON autor.id = a.autor_id
                WHERE a.solicitud_id = ? AND a.retirado_en IS NULL
                ORDER BY a.fecha, a.id
                """, (fila, n) -> new Adjunto(fila.getLong("id"), fila.getString("nombre"), fila.getLong("tamano"),
                fila.getString("autor"), fila.getTimestamp("fecha").toInstant(),
                puedeRetirar(usuario, solicitud, fila.getLong("autor_id"))), solicitudId);
        return new AdjuntosSolicitudResponse(solicitud.estaActiva(), usuario.tiene(Rol.COORDINADOR), archivos);
    }

    @Transactional
    public void subir(UsuarioAutenticado usuario, Long solicitudId, MultipartFile archivo) throws IOException {
        Solicitud solicitud = solicitudes.buscarParaModificar(usuario, solicitudId);
        if (!solicitud.estaActiva()) {
            throw new ConflictoSolicitudException("La solicitud no admite adjuntos nuevos en su estado actual.");
        }
        long vigentes = jdbc.queryForObject("""
                SELECT count(*) FROM adjuntos_solicitud WHERE solicitud_id = ? AND retirado_en IS NULL
                """, Long.class, solicitudId);
        if (vigentes >= MAXIMO_ADJUNTOS) {
            throw new ConflictoSolicitudException("La solicitud ya tiene 5 adjuntos vigentes.");
        }
        if (archivo.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona un archivo con contenido.");
        }
        if (archivo.getSize() > MAXIMO_BYTES) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "El archivo supera el máximo de 10 MB.");
        }
        String nombre = validarNombre(archivo.getOriginalFilename());
        TipoAdjunto tipo = TipoAdjunto.porNombre(nombre);
        if (tipo == null) {
            throw formatoInvalido();
        }
        byte[] contenido = archivo.getBytes();
        if (!tipo.coincideCon(contenido)) {
            throw formatoInvalido();
        }
        jdbc.update("""
                INSERT INTO adjuntos_solicitud (solicitud_id, autor_id, nombre, tipo, tamano, contenido)
                VALUES (?, ?, ?, ?, ?, ?)
                """, solicitudId, usuario.id(), nombre, tipo.name(), contenido.length, contenido);
        notificaciones.avisarParticipantes(solicitud, usuario, TipoNotificacion.ADJUNTO_NUEVO);
    }

    @Transactional(readOnly = true)
    public Descarga descargar(UsuarioAutenticado usuario, Long solicitudId, Long adjuntoId) {
        buscarVisible(usuario, solicitudId);
        return jdbc.query("""
                SELECT nombre, tipo, contenido
                FROM adjuntos_solicitud
                WHERE solicitud_id = ? AND id = ? AND retirado_en IS NULL
                """, (fila, n) -> new Descarga(fila.getString("nombre"),
                TipoAdjunto.valueOf(fila.getString("tipo")).tipoContenido(), fila.getBytes("contenido")),
                solicitudId, adjuntoId).stream().findFirst().orElseThrow(AdjuntosSolicitudService::noEncontrado);
    }

    @Transactional
    public void retirar(UsuarioAutenticado usuario, Long solicitudId, Long adjuntoId, String motivo) {
        Solicitud solicitud = solicitudes.buscarParaModificar(usuario, solicitudId);
        Long autorId = jdbc.query("""
                SELECT autor_id FROM adjuntos_solicitud
                WHERE solicitud_id = ? AND id = ? AND retirado_en IS NULL
                """, (fila, n) -> fila.getLong("autor_id"), solicitudId, adjuntoId)
                .stream().findFirst().orElseThrow(AdjuntosSolicitudService::noEncontrado);
        if (!puedeRetirar(usuario, solicitud, autorId)) {
            throw new AccessDeniedException("La cuenta no puede retirar este adjunto.");
        }
        String motivoRetiro = null;
        if (usuario.tiene(Rol.COORDINADOR)) {
            if (motivo == null || motivo.isBlank()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Escribe el motivo del retiro.");
            }
            motivoRetiro = motivo.strip();
        }
        jdbc.update("""
                UPDATE adjuntos_solicitud
                SET retirado_por_id = ?, retirado_en = clock_timestamp(), motivo_retiro = ?, contenido = NULL
                WHERE solicitud_id = ? AND id = ?
                """, usuario.id(), motivoRetiro, solicitudId, adjuntoId);
    }

    private Solicitud buscarVisible(UsuarioAutenticado usuario, Long solicitudId) {
        return solicitudes.buscarPorId(usuario, solicitudId)
                .orElseThrow(() -> new SolicitudNoEncontradaException(solicitudId));
    }

    private static boolean puedeRetirar(UsuarioAutenticado usuario, Solicitud solicitud, Long autorId) {
        return usuario.tiene(Rol.COORDINADOR) || (solicitud.getEstado() == EstadoSolicitud.PENDIENTE
                && SolicitudService.puedeEditar(usuario, solicitud) && usuario.id().equals(autorId));
    }

    private static String validarNombre(String original) {
        String nombre = original == null ? "" : original.strip();
        if (nombre.isEmpty() || nombre.length() > MAXIMO_NOMBRE || nombre.contains("/") || nombre.contains("\\")
                || nombre.codePoints().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Usa un nombre de archivo válido de hasta 200 caracteres.");
        }
        return nombre;
    }

    private static ResponseStatusException formatoInvalido() {
        return new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Selecciona un PDF, JPG, JPEG o PNG cuyo contenido coincida con su extensión.");
    }

    private static ResponseStatusException noEncontrado() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "El adjunto no está disponible.");
    }

    public record Descarga(String nombre, String tipoContenido, byte[] contenido) {
    }
}
