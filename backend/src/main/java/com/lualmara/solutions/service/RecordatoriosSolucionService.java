package com.lualmara.solutions.service;

import com.lualmara.solutions.model.TipoNotificacion;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class RecordatoriosSolucionService {

    private static final int TAMANO_LOTE = 200;
    private static final LocalTime HORA_AVISO = LocalTime.of(9, 0);
    private static final String SOLUCIONES_PENDIENTES = """
            FROM solicitudes s
            JOIN LATERAL (
                SELECT fecha
                FROM cambios_estado_solicitud
                WHERE solicitud_id = s.id AND estado_nuevo = 'RESUELTA'
                ORDER BY id DESC LIMIT 1
            ) ultima ON TRUE
            WHERE s.estado = 'RESUELTA' AND ultima.fecha < :corte
              AND EXISTS (
                  SELECT 1 FROM cuenta_roles
                  WHERE cuenta_id = s.solicitante_id AND rol = 'TRABAJADOR'
              )
              AND NOT EXISTS (
                  SELECT 1 FROM notificaciones_solicitud n
                  WHERE n.solicitud_id = s.id AND n.revision_resolucion = s.revision_resolucion AND n.tipo = :tipo
              )
            """;

    private final NamedParameterJdbcTemplate consultas;
    private final ZoneId zona;
    private final Set<LocalDate> festivos;

    public RecordatoriosSolucionService(JdbcTemplate jdbc,
            @Value("${app.recordatorios.zona:America/Bogota}") String zona,
            @Value("${app.recordatorios.festivos:}") String festivos) {
        this.consultas = new NamedParameterJdbcTemplate(jdbc);
        this.zona = ZoneId.of(zona);
        this.festivos = Arrays.stream(festivos.split(","))
                .map(String::strip).filter(fecha -> !fecha.isEmpty())
                .map(LocalDate::parse).collect(Collectors.toUnmodifiableSet());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean generarLote(Instant ahora) {
        var horaLocal = ahora.atZone(zona);
        LocalDate fecha = horaLocal.toLocalDate();
        if (horaLocal.toLocalTime().isBefore(HORA_AVISO)) {
            fecha = fecha.minusDays(1);
        }

        int primeros = generar(TipoNotificacion.RECORDATORIO_SOLUCION_3, corte(fecha, 3));
        int segundos = generar(TipoNotificacion.RECORDATORIO_SOLUCION_7, corte(fecha, 7));
        return primeros == TAMANO_LOTE || segundos == TAMANO_LOTE;
    }

    private int generar(TipoNotificacion tipo, Instant corte) {
        var parametros = new MapSqlParameterSource("tipo", tipo.name())
                .addValue("corte", Timestamp.from(corte))
                .addValue("limite", TAMANO_LOTE);
        var ids = consultas.queryForList("SELECT s.id " + SOLUCIONES_PENDIENTES + """
                ORDER BY s.id LIMIT :limite FOR UPDATE OF s SKIP LOCKED
                """, parametros, Long.class);
        if (ids.isEmpty()) {
            return 0;
        }
        // Verifica de nuevo después de obtener los bloqueos, con una nueva instantánea de lectura.
        return consultas.update("""
                INSERT INTO notificaciones_solicitud (solicitud_id, destinatario_id, tipo, revision_resolucion)
                SELECT s.id, s.solicitante_id, :tipo, s.revision_resolucion
                """ + SOLUCIONES_PENDIENTES + """
                  AND s.id IN (:ids)
                ON CONFLICT (solicitud_id, revision_resolucion, tipo) WHERE revision_resolucion IS NOT NULL
                DO NOTHING
                """, parametros.addValue("ids", ids));
    }

    private Instant corte(LocalDate fecha, int diasHabiles) {
        // La resolución debe ser anterior al primero de los días hábiles ya transcurridos.
        LocalDate dia = fecha.plusDays(1);
        for (int contados = 0; contados < diasHabiles;) {
            dia = dia.minusDays(1);
            if (dia.getDayOfWeek() != DayOfWeek.SATURDAY && dia.getDayOfWeek() != DayOfWeek.SUNDAY
                    && !festivos.contains(dia)) {
                contados++;
            }
        }
        return dia.atStartOfDay(zona).toInstant();
    }
}
