package com.lualmara.solutions.controller;

import com.lualmara.solutions.dto.CambiarEstadoSolicitudRequest;
import com.lualmara.solutions.dto.CambiarPrioridadSolicitudRequest;
import com.lualmara.solutions.dto.CancelarSolicitudRequest;
import com.lualmara.solutions.dto.AsignarSolicitudRequest;
import com.lualmara.solutions.dto.BandejaCoordinacionResponse;
import com.lualmara.solutions.dto.CategoriaResponse;
import com.lualmara.solutions.dto.ComentarioSolicitudRequest;
import com.lualmara.solutions.dto.DecisionResolucionRequest;
import com.lualmara.solutions.dto.PedirReasignacionRequest;
import com.lualmara.solutions.dto.PedirReduccionCapacidadRequest;
import com.lualmara.solutions.dto.DecidirReduccionCapacidadRequest;
import com.lualmara.solutions.dto.ReduccionCapacidadResponse;
import com.lualmara.solutions.dto.EventoSolicitudResponse;
import com.lualmara.solutions.dto.CrearSolicitudRequest;
import com.lualmara.solutions.dto.EditarSolicitudRequest;
import com.lualmara.solutions.dto.PaginaSolicitudesResponse;
import com.lualmara.solutions.dto.ResultadoBusquedaSolicitud;
import com.lualmara.solutions.dto.SolicitudResponse;
import com.lualmara.solutions.exception.SolicitudNoEncontradaException;
import com.lualmara.solutions.identidad.UsuarioAutenticado;
import com.lualmara.solutions.identidad.Cuentas;
import com.lualmara.solutions.identidad.CandidatoResponsable;
import com.lualmara.solutions.identidad.ResponsableResumen;
import com.lualmara.solutions.model.AmbitoSolicitudes;
import com.lualmara.solutions.model.EstadoSolicitud;
import com.lualmara.solutions.model.HitoHistorial;
import com.lualmara.solutions.model.PrioridadSolicitud;
import com.lualmara.solutions.model.Solicitud;
import com.lualmara.solutions.service.SolicitudService;
import com.lualmara.solutions.service.SolicitudService.FiltrosCoordinacion;
import com.lualmara.solutions.service.AsignacionService;
import com.lualmara.solutions.service.CapacidadService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/solicitudes")
public class SolicitudController {

    private static final int TAMANO_MAXIMO = 100;
    private static final Sort ORDEN_DEL_LISTADO = Sort.by(Sort.Direction.DESC, "fechaCreacion", "id");

    private final SolicitudService servicio;
    private final AsignacionService asignaciones;
    private final Cuentas cuentas;
    private final CapacidadService capacidad;

    public SolicitudController(SolicitudService servicio, AsignacionService asignaciones, Cuentas cuentas,
                               CapacidadService capacidad) {
        this.servicio = servicio;
        this.asignaciones = asignaciones;
        this.cuentas = cuentas;
        this.capacidad = capacidad;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SolicitudResponse crear(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @Valid @RequestBody CrearSolicitudRequest datos
    ) {
        return convertirEnRespuesta(usuario, servicio.crear(usuario, datos.titulo(), datos.descripcion(), datos.categoria()));
    }

    @GetMapping("/{id}")
    public SolicitudResponse consultarPorId(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id) {
        return servicio.buscarPorId(usuario, id)
                .map(solicitud -> convertirEnRespuesta(usuario, solicitud))
                .orElseThrow(() -> new SolicitudNoEncontradaException(id));
    }

    @PatchMapping("/{id}")
    public SolicitudResponse editar(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id,
            @Valid @RequestBody EditarSolicitudRequest datos
    ) {
        if (datos.getTitulo() == null && datos.getDescripcion() == null && datos.getCategoria() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Envía al menos el título, la descripción o la categoría.");
        }
        return convertirEnRespuesta(usuario,
                servicio.editar(usuario, id, datos.getTitulo(), datos.getDescripcion(), datos.getCategoria()));
    }

    @PatchMapping("/{id}/estado")
    public SolicitudResponse cambiarEstado(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id,
            @Valid @RequestBody CambiarEstadoSolicitudRequest datos
    ) {
        EstadoSolicitud estado;
        try {
            estado = EstadoSolicitud.valueOf(datos.estado());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El estado indicado no es válido.");
        }
        return convertirEnRespuesta(usuario, servicio.cambiarEstado(usuario, id, estado, datos.solucion()));
    }

    @PatchMapping("/{id}/prioridad")
    public SolicitudResponse cambiarPrioridad(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id,
            @Valid @RequestBody CambiarPrioridadSolicitudRequest datos
    ) {
        return convertirEnRespuesta(usuario, servicio.cambiarPrioridad(usuario, id, datos.nivel(), datos.motivo()));
    }

    @GetMapping("/{id}/historial")
    public List<EventoSolicitudResponse> historial(@AuthenticationPrincipal UsuarioAutenticado usuario,
                                                   @PathVariable("id") Long id) {
        return servicio.historial(usuario, id);
    }

    @PostMapping("/{id}/cancelacion")
    public SolicitudResponse cancelar(@AuthenticationPrincipal UsuarioAutenticado usuario,
                                      @PathVariable("id") Long id, @Valid @RequestBody CancelarSolicitudRequest datos) {
        return convertirEnRespuesta(usuario,
                servicio.cancelar(usuario, id, datos.motivo(), datos.justificacion(), datos.solicitudOriginalId()));
    }

    @PostMapping("/{id}/decision")
    public SolicitudResponse decidirResolucion(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id,
            @Valid @RequestBody DecisionResolucionRequest datos
    ) {
        return convertirEnRespuesta(usuario, servicio.decidirResolucion(usuario, id, EstadoSolicitud.valueOf(datos.estado()),
                datos.revisionResolucion(), datos.motivo()));
    }

    @PostMapping("/{id}/comentarios")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void comentar(@AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id,
                         @Valid @RequestBody ComentarioSolicitudRequest datos) {
        servicio.comentar(usuario, id, datos.mensaje());
    }

    @GetMapping("/{id}/responsables")
    public List<CandidatoResponsable> candidatos(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id,
            @RequestParam("categoria") String categoria,
            @RequestParam(name = "reasignacionId", required = false) Long reasignacionId
    ) {
        return asignaciones.candidatos(usuario, id, categoria, reasignacionId);
    }

    @PostMapping("/{id}/asignacion")
    public SolicitudResponse asignar(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id,
            @Valid @RequestBody AsignarSolicitudRequest datos
    ) {
        return convertirEnRespuesta(usuario,
                asignaciones.confirmar(usuario, id, datos.categoria(), datos.responsableId(),
                        datos.reasignacionId(), datos.cambioPrioridad()));
    }

    @PostMapping("/{id}/pedir-reasignacion")
    public SolicitudResponse pedirReasignacion(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id,
            @Valid @RequestBody PedirReasignacionRequest datos
    ) {
        return convertirEnRespuesta(usuario, asignaciones.pedirReasignacion(usuario, id, datos.motivo()));
    }

    @PostMapping("/{id}/reduccion-capacidad")
    public SolicitudResponse pedirReduccionCapacidad(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id,
            @Valid @RequestBody PedirReduccionCapacidadRequest datos
    ) {
        return convertirEnRespuesta(usuario, capacidad.pedir(usuario, id, datos.limite(), datos.motivo()));
    }

    @PostMapping("/{id}/reduccion-capacidad/decision")
    public SolicitudResponse decidirReduccionCapacidad(
            @AuthenticationPrincipal UsuarioAutenticado usuario, @PathVariable("id") Long id,
            @Valid @RequestBody DecidirReduccionCapacidadRequest datos
    ) {
        return convertirEnRespuesta(usuario, capacidad.decidir(usuario, id, datos.reduccionId(), datos.aprobada()));
    }

    @GetMapping
    public PaginaSolicitudesResponse listar(
            @AuthenticationPrincipal UsuarioAutenticado usuario,
            @RequestParam(name = "ambito", defaultValue = "PROPIAS") AmbitoSolicitudes ambito,
            @RequestParam(name = "pagina", defaultValue = "0") int pagina,
            @RequestParam(name = "tamano", defaultValue = "20") int tamano,
            @RequestParam(name = "estado", required = false) EstadoSolicitud estado,
            @RequestParam(name = "categoria", required = false) String categoria,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "responsable", required = false) String responsable,
            @RequestParam(name = "reasignacionPendiente", defaultValue = "false") boolean reasignacionPendiente,
            @RequestParam(name = "creadaDesde", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate creadaDesde,
            @RequestParam(name = "creadaHasta", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate creadaHasta,
            @RequestParam(name = "hito", required = false) HitoHistorial hito,
            @RequestParam(name = "hitoDesde", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hitoDesde,
            @RequestParam(name = "hitoHasta", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hitoHasta,
            @RequestParam(name = "prioridad", required = false) PrioridadSolicitud prioridad,
            @RequestParam(name = "prioridadPrimero", defaultValue = "false") boolean prioridadPrimero,
            @RequestParam(name = "antiguasPrimero", defaultValue = "false") boolean antiguasPrimero
    ) {
        Sort orden = (antiguasPrimero || prioridadPrimero) ? Sort.by(Sort.Direction.ASC, "fechaCreacion", "id") : ORDEN_DEL_LISTADO;
        PageRequest paginacion = validarPaginacion(pagina, tamano, orden);
        var filtros = FiltrosCoordinacion.de(q, responsable, reasignacionPendiente,
                creadaDesde, creadaHasta, antiguasPrimero, hito, hitoDesde, hitoHasta);

        var solicitudes = servicio.listar(usuario, ambito, estado, categoria, prioridad, prioridadPrimero,
                filtros, paginacion);
        var responsables = cuentas.responsablesPorId(solicitudes.getContent().stream()
                .map(Solicitud::getResponsableId).filter(Objects::nonNull).collect(Collectors.toSet()));
        var reducciones = capacidad.vigentes(solicitudes.getContent().stream()
                .map(Solicitud::getId).collect(Collectors.toSet()));
        Page<SolicitudResponse> resultado = solicitudes.map(solicitud -> convertirEnRespuesta(usuario, solicitud,
                solicitud.getResponsableId() == null ? null : responsables.get(solicitud.getResponsableId()),
                reducciones.get(solicitud.getId())));
        return new PaginaSolicitudesResponse(resultado.getContent(), resultado.getNumber(), resultado.getSize(),
                resultado.getTotalElements(), resultado.getTotalPages());
    }

    @GetMapping("/busqueda")
    public ResultadoBusquedaSolicitud.Pagina buscar(
            @AuthenticationPrincipal UsuarioAutenticado usuario,
            @RequestParam(name = "q", defaultValue = "") String q,
            @RequestParam(name = "pagina", defaultValue = "0") int pagina,
            @RequestParam(name = "tamano", defaultValue = "20") int tamano
    ) {
        var resultado = servicio.buscar(usuario, q, validarPaginacion(pagina, tamano, Sort.unsorted()));
        return new ResultadoBusquedaSolicitud.Pagina(resultado.getContent(), resultado.getNumber(),
                resultado.getSize(), resultado.getTotalElements(), resultado.getTotalPages());
    }

    private static PageRequest validarPaginacion(int pagina, int tamano, Sort orden) {
        if (pagina < 0 || tamano < 1 || tamano > TAMANO_MAXIMO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La página debe ser mayor o igual a 0 y el tamaño debe estar entre 1 y " + TAMANO_MAXIMO + ".");
        }
        PageRequest paginacion = PageRequest.of(pagina, tamano, orden);
        if (paginacion.getOffset() > Integer.MAX_VALUE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La combinación de página y tamaño supera el desplazamiento máximo permitido.");
        }
        return paginacion;
    }

    @GetMapping("/bandeja-coordinacion")
    public BandejaCoordinacionResponse bandejaCoordinacion(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return servicio.bandejaCoordinacion(usuario);
    }

    private SolicitudResponse convertirEnRespuesta(UsuarioAutenticado usuario, Solicitud solicitud) {
        Long id = solicitud.getResponsableId();
        return convertirEnRespuesta(usuario, solicitud, id == null ? null : cuentas.responsablesPorId(Set.of(id)).get(id),
                capacidad.vigentes(Set.of(solicitud.getId())).get(solicitud.getId()));
    }

    private static SolicitudResponse convertirEnRespuesta(
            UsuarioAutenticado usuario, Solicitud solicitud, ResponsableResumen responsable,
            ReduccionCapacidadResponse reduccion
    ) {
        return new SolicitudResponse(
                solicitud.getId(),
                solicitud.getTitulo(),
                solicitud.getDescripcion(),
                solicitud.getCategoria() == null ? null : CategoriaResponse.de(solicitud.getCategoria()),
                responsable,
                solicitud.getEstado(),
                solicitud.getPrioridad(),
                solicitud.getFechaCreacion(),
                SolicitudService.puedeEditar(usuario, solicitud) && solicitud.admiteEdicion(),
                SolicitudService.puedeCambiarEstado(usuario, solicitud)
                        && (solicitud.getEstado() == EstadoSolicitud.ASIGNADA || solicitud.getEstado() == EstadoSolicitud.EN_PROCESO
                            || solicitud.getEstado() == EstadoSolicitud.REABIERTA),
                SolicitudService.puedeComentar(usuario, solicitud),
                usuario.id().equals(solicitud.getSolicitanteId()),
                solicitud.getRevisionResolucion(),
                solicitud.getReasignacionPendienteId(),
                SolicitudService.puedeCambiarEstado(usuario, solicitud) && solicitud.admiteReasignacion()
                        && solicitud.getReasignacionPendienteId() == null,
                reduccion
        );
    }
}
