package com.lualmara.solutions.repository;

import com.lualmara.solutions.dto.ResultadoBusquedaSolicitud;
import com.lualmara.solutions.model.CategoriaSolicitud;
import com.lualmara.solutions.model.EstadoSolicitud;
import com.lualmara.solutions.model.PrioridadSolicitud;
import com.lualmara.solutions.model.Solicitud;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface SolicitudRepository extends JpaRepository<Solicitud, Long> {

    String COINCIDE_TITULO = """
            (locate(:texto, lower(translate(function('normalize' as String, s.titulo),
                'ÁÉÍÓÚÜáéíóúüÑ', 'AEIOUUaeiouuñ'))) > 0)
            """;
    String COINCIDE_DESCRIPCION = """
            (locate(:texto, lower(translate(function('normalize' as String, s.descripcion),
                'ÁÉÍÓÚÜáéíóúüÑ', 'AEIOUUaeiouuñ'))) > 0)
            """;
    String FILTRO_BUSQUEDA_VISIBLE = """
            where (:coordinacion = true
                or (:solicitante = true and s.solicitanteId = :usuario)
                or (:responsable = true and s.responsableId = :usuario))
              and (s.id = :idBuscado or (:idBuscado is null and (
            """ + COINCIDE_TITULO + " or " + COINCIDE_DESCRIPCION + ")))";

    @Query(value = """
            select new com.lualmara.solutions.dto.ResultadoBusquedaSolicitud(
                s.id, s.titulo, c.nombre, s.estado, s.prioridad)
            from Solicitud s left join s.categoria c
            """ + FILTRO_BUSQUEDA_VISIBLE + """
            order by case when s.id = :idBuscado then 0 when
            """ + COINCIDE_TITULO + """
            then 1 else 2 end, s.fechaCreacion desc, s.id desc
            """, countQuery = "select count(s) from Solicitud s " + FILTRO_BUSQUEDA_VISIBLE)
    Page<ResultadoBusquedaSolicitud> buscarVisibles(
            @Param("usuario") Long usuario, @Param("coordinacion") boolean coordinacion,
            @Param("solicitante") boolean solicitante, @Param("responsable") boolean responsable,
            @Param("idBuscado") Long idBuscado, @Param("texto") String texto, Pageable paginacion
    );

    default Page<Solicitud> buscarFiltradas(
            Long solicitanteId, Long responsableId, EstadoSolicitud estado, CategoriaSolicitud categoria,
            boolean sinCategoria, boolean sinResponsable, Pageable paginacion
    ) {
        return buscarFiltradas(solicitanteId, responsableId, estado, categoria, sinCategoria, sinResponsable,
                false, null, "", null, null, null, null, null, null, false, paginacion);
    }

    @EntityGraph(attributePaths = "categoria")
    @Query("""
            select s from Solicitud s
            where (:solicitanteId is null or s.solicitanteId = :solicitanteId)
              and (:responsableId is null or s.responsableId = :responsableId)
              and (:sinResponsable = false or s.responsableId is null)
              and (:estado is null or s.estado = :estado)
              and (:prioridad is null or s.prioridad = :prioridad)
              and (:categoria is null or s.categoria = :categoria)
              and (:sinCategoria = false or s.categoria is null)
              and (:reasignacionPendiente = false or s.reasignacionPendienteId is not null)
              and (:idBuscado is null or s.id = :idBuscado)
              and (:texto = '' or
            """ + COINCIDE_TITULO + " or " + COINCIDE_DESCRIPCION + """
              )
              and s.fechaCreacion >= coalesce(:desde, s.fechaCreacion)
              and (cast(:hastaExclusiva as Instant) is null or s.fechaCreacion < :hastaExclusiva)
              and (:hito is null or exists (
                  select 1 from FechasHistorialSolicitud h where h.solicitudId = s.id
                    and ((:hito = 'PRIMERA_RESOLUCION'
                          and h.primeraResolucion >= :hitoDesde and h.primeraResolucion < :hitoHastaExclusiva)
                      or (:hito = 'CIERRE' and h.cierre >= :hitoDesde and h.cierre < :hitoHastaExclusiva))
              ))
            order by case when :prioridadPrimero = true then
                case s.prioridad when CRITICA then 1 when ALTA then 2 when NORMAL then 3 else 4 end
                else 0 end
            """)
    Page<Solicitud> buscarFiltradas(
            @Param("solicitanteId") Long solicitanteId, @Param("responsableId") Long responsableId,
            @Param("estado") EstadoSolicitud estado, @Param("categoria") CategoriaSolicitud categoria,
            @Param("sinCategoria") boolean sinCategoria, @Param("sinResponsable") boolean sinResponsable,
            @Param("reasignacionPendiente") boolean reasignacionPendiente, @Param("idBuscado") Long idBuscado,
            @Param("texto") String texto, @Param("desde") Instant desde, @Param("hastaExclusiva") Instant hastaExclusiva,
            @Param("hito") String hito, @Param("hitoDesde") Instant hitoDesde,
            @Param("hitoHastaExclusiva") Instant hitoHastaExclusiva,
            @Param("prioridad") PrioridadSolicitud prioridad, @Param("prioridadPrimero") boolean prioridadPrimero,
            Pageable paginacion
    );

    @Query("select distinct s.responsableId from Solicitud s where s.responsableId is not null")
    List<Long> responsablesDeSolicitudes();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Solicitud> findForUpdateById(Long id);
}
