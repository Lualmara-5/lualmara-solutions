package com.lualmara.solutions.service;

import com.lualmara.solutions.model.EstadoSolicitud;
import com.lualmara.solutions.model.CategoriaSolicitud;
import com.lualmara.solutions.identidad.Rol;
import com.lualmara.solutions.identidad.UsuarioAutenticado;
import com.lualmara.solutions.model.Solicitud;
import com.lualmara.solutions.repository.SolicitudRepository;
import com.lualmara.solutions.repository.CategoriaSolicitudRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SolicitudServiceTests {

    private static final String CODIGO_CATEGORIA = "ACCESO_CUENTAS";

    @Mock
    private SolicitudRepository repositorio;

    @Mock
    private CategoriaSolicitudRepository categorias;

    @Mock
    private CategoriaSolicitud categoria;

    @Mock
    private UsuarioAutenticado usuario;

    @Mock
    private NotificacionesService notificaciones;

    @BeforeEach
    void prepararUsuario() {
        when(usuario.tiene(Rol.TRABAJADOR)).thenReturn(true);
        when(categorias.findById(CODIGO_CATEGORIA)).thenReturn(Optional.of(categoria));
    }

    @Test
    void creaUnaSolicitudPendienteYDevuelveElResultadoDelRepositorio() {
        String titulo = "Error al ingresar";
        String descripcion = "El formulario rechaza mis datos.";
        Solicitud guardada = new Solicitud(titulo, descripcion);
        when(repositorio.save(any(Solicitud.class))).thenReturn(guardada);
        SolicitudService servicio = new SolicitudService(repositorio, categorias, null, null, null, notificaciones);

        Solicitud resultado = servicio.crear(usuario, titulo, descripcion, CODIGO_CATEGORIA);

        ArgumentCaptor<Solicitud> captor = ArgumentCaptor.forClass(Solicitud.class);
        verify(repositorio).save(captor.capture());
        Solicitud enviada = captor.getValue();
        assertEquals(titulo, enviada.getTitulo());
        assertEquals(descripcion, enviada.getDescripcion());
        assertSame(categoria, enviada.getCategoria());
        verify(notificaciones).avisarCoordinacion(guardada, usuario,
                com.lualmara.solutions.model.TipoNotificacion.SOLICITUD_CREADA);
        assertEquals(EstadoSolicitud.PENDIENTE, enviada.getEstado());
        assertNotNull(enviada.getFechaCreacion());
        assertSame(guardada, resultado);
    }

    @Test
    void rechazaDatosInvalidosAntesDeUsarElRepositorio() {
        SolicitudService servicio = new SolicitudService(repositorio, categorias, null, null, null, notificaciones);

        assertThrows(IllegalArgumentException.class, () -> servicio.crear(usuario, " ", "Detalle", CODIGO_CATEGORIA));
        assertThrows(IllegalArgumentException.class, () -> servicio.crear(usuario, "Título", null, CODIGO_CATEGORIA));
        assertThrows(IllegalArgumentException.class, () -> servicio.crear(usuario, "x".repeat(151), "Detalle", CODIGO_CATEGORIA));
        assertThrows(IllegalArgumentException.class, () -> servicio.crear(usuario, "Título", "x".repeat(4001), CODIGO_CATEGORIA));

        verifyNoInteractions(repositorio);
    }
}
