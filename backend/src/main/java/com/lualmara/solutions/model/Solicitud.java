package com.lualmara.solutions.model;

import com.lualmara.solutions.exception.ConflictoSolicitudException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "solicitudes")
public class Solicitud {

    public static final int LONGITUD_MAXIMA_TITULO = 150;
    public static final int LONGITUD_MAXIMA_DESCRIPCION = 4000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "solicitante_id", updatable = false)
    private Long solicitanteId;

    @Column(name = "responsable_id")
    private Long responsableId;

    @Column(name = "reasignacion_pendiente_id")
    private Long reasignacionPendienteId;

    @ManyToOne
    @JoinColumn(name = "categoria_codigo")
    private CategoriaSolicitud categoria;

    @Column(nullable = false, length = LONGITUD_MAXIMA_TITULO)
    private String titulo;

    @Column(nullable = false, length = LONGITUD_MAXIMA_DESCRIPCION)
    private String descripcion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstadoSolicitud estado;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 7)
    private PrioridadSolicitud prioridad = PrioridadSolicitud.NORMAL;

    @Column(name = "revision_resolucion", nullable = false)
    private int revisionResolucion;

    @Column(name = "fecha_creacion", nullable = false, updatable = false)
    private Instant fechaCreacion;

    protected Solicitud() {
    }

    public Solicitud(String titulo, String descripcion) {
        this(titulo, descripcion, null);
    }

    public Solicitud(String titulo, String descripcion, Long solicitanteId) {
        this(titulo, descripcion, solicitanteId, null);
    }

    public Solicitud(String titulo, String descripcion, Long solicitanteId, CategoriaSolicitud categoria) {
        this.titulo = validarTexto(titulo, "El título", LONGITUD_MAXIMA_TITULO);
        this.descripcion = validarTexto(descripcion, "La descripción", LONGITUD_MAXIMA_DESCRIPCION);
        this.estado = EstadoSolicitud.PENDIENTE;
        this.fechaCreacion = Instant.now();
        this.solicitanteId = solicitanteId;
        this.categoria = categoria;
    }

    public Long getId() {
        return id;
    }

    public Long getSolicitanteId() {
        return solicitanteId;
    }

    public Long getResponsableId() {
        return responsableId;
    }

    public Long getReasignacionPendienteId() {
        return reasignacionPendienteId;
    }

    public boolean admiteReasignacion() {
        return categoria != null && responsableId != null &&
                (estado == EstadoSolicitud.ASIGNADA || estado == EstadoSolicitud.EN_PROCESO || estado == EstadoSolicitud.REABIERTA);
    }

    public void registrarPeticionReasignacion(Long peticionId) {
        reasignacionPendienteId = peticionId;
    }

    public void reasignar(Long responsableId) {
        this.responsableId = responsableId;
        reasignacionPendienteId = null;
    }

    public void cancelarReasignacion() {
        reasignacionPendienteId = null;
    }

    public CategoriaSolicitud getCategoria() {
        return categoria;
    }

    public String getTitulo() {
        return titulo;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public EstadoSolicitud getEstado() {
        return estado;
    }

    public PrioridadSolicitud getPrioridad() {
        return prioridad;
    }

    public boolean admiteCambioPrioridad() {
        return estaActiva();
    }

    public void cambiarPrioridad(PrioridadSolicitud prioridad) {
        if (!admiteCambioPrioridad()) {
            throw new ConflictoSolicitudException("La solicitud no admite cambios de prioridad en su estado actual.");
        }
        this.prioridad = prioridad;
    }

    public int getRevisionResolucion() {
        return revisionResolucion;
    }

    public boolean admiteEdicion() {
        return admiteCancelacion();
    }

    public boolean admiteCancelacion() {
        return estaActiva();
    }

    public boolean estaActiva() {
        return switch (estado) {
            case PENDIENTE, ASIGNADA, EN_PROCESO, REABIERTA -> true;
            case RESUELTA, CERRADA, CANCELADA -> false;
        };
    }

    public void cancelar() {
        if (!admiteCancelacion()) {
            throw new ConflictoSolicitudException("La solicitud no se puede cancelar en su estado actual.");
        }
        estado = EstadoSolicitud.CANCELADA;
    }

    public Instant getFechaCreacion() {
        return fechaCreacion;
    }

    public void editar(String titulo, String descripcion) {
        editar(titulo, descripcion, null);
    }

    public void editar(String titulo, String descripcion, CategoriaSolicitud nuevaCategoria) {
        if (!admiteEdicion()) {
            throw new ConflictoSolicitudException("Una solicitud resuelta, cerrada o cancelada no se puede editar.");
        }
        boolean cambiaCategoria = nuevaCategoria != null
                && (categoria == null || !categoria.getCodigo().equals(nuevaCategoria.getCodigo()));
        if (cambiaCategoria && estado != EstadoSolicitud.PENDIENTE) {
            throw new ConflictoSolicitudException("Solo puedes cambiar la categoría de una solicitud pendiente.");
        }

        String nuevoTitulo = titulo == null ? this.titulo : validarTexto(titulo, "El título", LONGITUD_MAXIMA_TITULO);
        String nuevaDescripcion = descripcion == null ? this.descripcion
                : validarTexto(descripcion, "La descripción", LONGITUD_MAXIMA_DESCRIPCION);
        this.titulo = nuevoTitulo;
        this.descripcion = nuevaDescripcion;
        if (cambiaCategoria) {
            this.categoria = nuevaCategoria;
        }
    }

    public void asignar(CategoriaSolicitud categoria, Long responsableId) {
        if (estado != EstadoSolicitud.PENDIENTE || this.responsableId != null) {
            throw new ConflictoSolicitudException("La solicitud ya no está pendiente de asignación.");
        }
        if (responsableId.equals(solicitanteId)) {
            throw new ConflictoSolicitudException("El solicitante no puede atender su propia solicitud.");
        }
        this.categoria = categoria;
        this.responsableId = responsableId;
        this.estado = EstadoSolicitud.ASIGNADA;
    }

    public void cambiarEstado(EstadoSolicitud nuevoEstado) {
        if (estado == nuevoEstado) {
            return;
        }

        boolean permitido = switch (estado) {
            case ASIGNADA, REABIERTA -> nuevoEstado == EstadoSolicitud.EN_PROCESO;
            case EN_PROCESO -> nuevoEstado == EstadoSolicitud.RESUELTA;
            case RESUELTA -> nuevoEstado == EstadoSolicitud.CERRADA || nuevoEstado == EstadoSolicitud.REABIERTA;
            case PENDIENTE, CERRADA, CANCELADA -> false;
        };
        if (!permitido) {
            throw new ConflictoSolicitudException("La solicitud no puede pasar de " + estado + " a " + nuevoEstado + ".");
        }
        estado = nuevoEstado;
        if (estado == EstadoSolicitud.RESUELTA) {
            revisionResolucion++;
        }
    }

    private static String validarTexto(String texto, String campo, int longitudMaxima) {
        if (texto == null || texto.isBlank()) {
            throw new IllegalArgumentException(campo + " debe contener texto.");
        }
        if (texto.length() > longitudMaxima) {
            throw new IllegalArgumentException(campo + " admite hasta " + longitudMaxima + " caracteres.");
        }
        return texto;
    }
}
