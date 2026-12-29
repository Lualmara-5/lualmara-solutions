package com.lualmara.solutions.service;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

@Service
public class CoordinacionService {

    private final NamedParameterJdbcTemplate consultas;

    public CoordinacionService(JdbcTemplate jdbc) {
        this.consultas = new NamedParameterJdbcTemplate(jdbc);
    }

    public List<Carga> cargarResponsables() {
        return consultas.query("""
                SELECT c.id, c.nombre, carga.disponible, carga.activas, carga.limite
                FROM cuentas c
                JOIN cuenta_roles rol ON rol.cuenta_id = c.id AND rol.rol = 'RESPONSABLE'
                JOIN cargas_responsables carga ON carga.cuenta_id = c.id
                ORDER BY c.nombre, c.id
                """, (fila, n) -> new Carga(fila.getString("id"), fila.getString("nombre"),
                fila.getBoolean("disponible"), fila.getLong("activas"), fila.getInt("limite")));
    }

    public Tiempos medirTiempos(LocalDate desde, LocalDate hasta) {
        if (desde.getYear() < 1 || hasta.getYear() > 9999 || hasta.isBefore(desde)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Indica un período válido con fechas de cuatro dígitos y la fecha final posterior o igual a la inicial.");
        }

        return consultas.queryForObject("""
                WITH hitos AS (
                    SELECT 'ASIGNACION' AS tipo, solicitud_id, min(fecha) AS fecha
                    FROM asignaciones_solicitud
                    WHERE fecha < :hastaExclusiva
                    GROUP BY solicitud_id
                    HAVING min(fecha) >= :desde
                    UNION ALL
                    SELECT 'RESOLUCION', solicitud_id, primera_resolucion
                    FROM fechas_historial_solicitud
                    WHERE primera_resolucion >= :desde AND primera_resolucion < :hastaExclusiva
                ), duraciones AS (
                    SELECT h.tipo, EXTRACT(EPOCH FROM h.fecha - s.fecha_creacion) / 3600 AS horas
                    FROM hitos h
                    JOIN solicitudes s ON s.id = h.solicitud_id
                    WHERE h.fecha >= s.fecha_creacion
                )
                SELECT count(*) FILTER (WHERE tipo = 'ASIGNACION') AS casos_asignacion,
                       percentile_cont(0.5) WITHIN GROUP (ORDER BY horas)
                           FILTER (WHERE tipo = 'ASIGNACION') AS mediana_asignacion,
                       count(*) FILTER (WHERE tipo = 'RESOLUCION') AS casos_resolucion,
                       percentile_cont(0.5) WITHIN GROUP (ORDER BY horas)
                           FILTER (WHERE tipo = 'RESOLUCION') AS mediana_resolucion,
                       (SELECT count(*) FROM solicitudes
                        WHERE fecha_creacion >= :desde AND fecha_creacion < :hastaExclusiva) AS creadas,
                       (SELECT count(*) FROM fechas_historial_solicitud
                        WHERE cierre >= :desde AND cierre < :hastaExclusiva) AS cerradas
                FROM duraciones
                """, Map.of("desde", desde.atStartOfDay().atOffset(ZoneOffset.UTC),
                "hastaExclusiva", hasta.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC)),
                (fila, n) -> {
                    long resueltas = fila.getLong("casos_resolucion");
                    return new Tiempos(
                            new Mediana(fila.getLong("casos_asignacion"), fila.getObject("mediana_asignacion", Double.class)),
                            new Mediana(resueltas, fila.getObject("mediana_resolucion", Double.class)),
                            new Volumen(fila.getLong("creadas"), resueltas, fila.getLong("cerradas")));
                });
    }

    public record Carga(String id, String nombre, boolean disponible, long solicitudesActivas, int limite) {
    }

    public record Tiempos(Mediana primeraAsignacion, Mediana primeraResolucion, Volumen volumen) {
    }

    public record Volumen(long creadas, long resueltasPrimeraVez, long cerradas) {
    }

    public record Mediana(long casos, Double horas) {
    }
}
