import { DatePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  Injector,
  afterNextRender,
  afterRenderEffect,
  computed,
  inject,
  signal,
  viewChild,
} from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, RouterLink } from '@angular/router';
import {
  BehaviorSubject,
  Observable,
  catchError,
  combineLatest,
  distinctUntilChanged,
  finalize,
  map,
  of,
  startWith,
  switchMap,
} from 'rxjs';
import { Formulario } from './formulario';
import { Asignar } from './asignar';
import { Adjuntos } from './adjuntos';
import { Sesion } from '../identidad/sesion';
import {
  DatosSolicitud,
  DecisionResolucion,
  EstadoSolicitud,
  EventoSolicitud,
  MotivoCancelacion,
  ProblemaSolicitud,
  Solicitud,
  SolicitudesApi,
  estadosSolicitud,
  leerProblema,
  motivosCancelacion,
  nombreEstado,
  nombreMotivoCancelacion,
  nombrePrioridad,
  prioridadesSolicitud,
} from './solicitudes-api';

const CARGANDO = { tipo: 'cargando' } as const;
type VistaActividad =
  | typeof CARGANDO
  | { tipo: 'datos'; eventos: EventoSolicitud[] }
  | { tipo: 'error'; detalle: string };
type VistaDetalle =
  | typeof CARGANDO
  | { tipo: 'datos'; id: string; solicitud: Solicitud; actividad: VistaActividad }
  | { tipo: 'error' | 'no-encontrada'; detalle: string };

const siguienteEstado: Record<EstadoSolicitud, EstadoSolicitud | null> = {
  PENDIENTE: null,
  ASIGNADA: 'EN_PROCESO',
  EN_PROCESO: 'RESUELTA',
  RESUELTA: null,
  CERRADA: null,
  REABIERTA: 'EN_PROCESO',
  CANCELADA: null,
};

type OperacionDetalle = 'edicion' | 'estado' | 'comentario' | 'reasignacion' | 'capacidad' | 'cancelacion' | 'prioridad';

@Component({
  selector: 'app-detalle',
  imports: [DatePipe, Formulario, Asignar, Adjuntos, RouterLink],
  templateUrl: './detalle.html',
  styleUrls: ['./detalle.css', './detalle-historial.css'],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Detalle {
  private readonly api = inject(SolicitudesApi);
  private readonly sesion = inject(Sesion);
  private readonly ruta = inject(ActivatedRoute);
  private readonly destroy = inject(DestroyRef);
  private readonly injector = inject(Injector);
  private readonly elemento = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly recargar = new BehaviorSubject<void>(undefined);
  private readonly recargaActividad = new BehaviorSubject<void>(undefined);
  private readonly fragmento = toSignal(this.ruta.fragment);
  private readonly respuestaSolucion = viewChild<ElementRef<HTMLButtonElement>>('respuestaSolucion');
  private readonly tituloDetalle = viewChild<ElementRef<HTMLElement>>('tituloDetalle');
  private enlaceAtendido: string | null = null;
  private readonly ids = this.ruta.paramMap.pipe(
    map((params) => params.get('id') ?? ''),
    distinctUntilChanged(),
  );
  private readonly id = toSignal(this.ids, {
    initialValue: this.ruta.snapshot.paramMap.get('id') ?? '',
  });
  private readonly actualizada = signal<{ id: string; solicitud: Solicitud } | null>(null);
  private readonly idEdicion = signal<string | null>(null);
  private readonly idAsignacion = signal<string | null>(null);
  private readonly idResolucion = signal<string | null>(null);
  private readonly idPeticionReasignacion = signal<string | null>(null);
  private readonly idPeticionCapacidad = signal<string | null>(null);
  private readonly idCancelacion = signal<string | null>(null);
  private readonly idCambioPrioridad = signal<string | null>(null);
  private readonly decisionPendiente = signal<{
    id: string;
    estado: DecisionResolucion;
    revisionResolucion: number;
  } | null>(null);
  protected readonly bandeja = toSignal(this.ruta.queryParamMap.pipe(map((params) => {
    if (params.get('origen') === 'busqueda') return '/buscar';
    if (params.get('origen') === 'notificaciones') return '/notificaciones';
    switch (params.get('ambito')) {
      case 'TODAS': return '/solicitudes/todas';
      case 'ASIGNADAS': return '/solicitudes/asignadas';
      default: return this.sesion.perfil()?.roles.includes('COORDINADOR') ? '/solicitudes/todas' : '/solicitudes';
    }
  })), { initialValue: '/solicitudes' });
  protected readonly nombres = nombreEstado;
  protected readonly nombresPrioridad = nombrePrioridad;
  protected readonly prioridades = prioridadesSolicitud;
  protected readonly ocupado = signal<OperacionDetalle | null>(null);
  protected readonly motivosCancelacion = motivosCancelacion;
  protected readonly nombresMotivo = nombreMotivoCancelacion;
  protected readonly motivoCancelacion = signal<MotivoCancelacion | ''>('');
  protected readonly orientacionSeguimiento: Record<EstadoSolicitud, string> = {
    PENDIENTE: 'La solicitud está en espera de asignación.',
    ASIGNADA: 'La solicitud ya tiene responsable y está pendiente de iniciar la atención.',
    EN_PROCESO: 'La solicitud está en atención. Consulta las novedades en Actividad.',
    RESUELTA: 'Se registró una solución y está pendiente de confirmación.',
    CERRADA: 'La solución fue confirmada y la solicitud quedó cerrada.',
    REABIERTA: 'La solicitud se reabrió y está pendiente de retomar la atención.',
    CANCELADA: 'La solicitud fue cancelada. El motivo quedó registrado en Actividad.',
  };
  protected readonly orientacionCancelacion: Record<MotivoCancelacion, string> = {
    DUPLICADA: 'Explica por qué los dos registros corresponden a la misma necesidad del solicitante.',
    RETIRO_SOLICITADO: 'Indica cuándo y por qué canal se pidió el retiro. Incluye una referencia al mensaje si está disponible.',
    REGISTRO_ERRONEO: 'Describe el error concreto y por qué requiere cancelar la solicitud.',
    FUERA_DE_ALCANCE: 'Explica por qué está fuera de alcance e indica dónde debe continuar el solicitante.',
  };
  protected readonly problema = signal<ProblemaSolicitud | null>(null);
  protected readonly confirmacion = signal('');
  protected readonly vista = toSignal(
    combineLatest([this.ids, this.recargar]).pipe(
      switchMap(([id]) =>
        combineLatest([
          this.api.consultar(id),
          this.recargaActividad.pipe(switchMap(() => this.api.historial(id).pipe(
            map((eventos): VistaActividad => ({ tipo: 'datos', eventos })),
            catchError((error: unknown) =>
              of<VistaActividad>({
                tipo: 'error',
                detalle: error instanceof HttpErrorResponse && error.status === 404
                  ? 'El servidor no pudo entregar el historial de esta solicitud.'
                  : leerProblema(error, 'No se pudo cargar la actividad.').detalle,
              }),
            ),
            startWith(CARGANDO),
          ))),
        ]).pipe(
          map(([solicitud, actividad]): VistaDetalle => ({ tipo: 'datos', id, solicitud, actividad })),
          catchError((error: unknown) => {
            const tipo =
              error instanceof HttpErrorResponse && error.status === 404
                ? 'no-encontrada'
                : 'error';
            return of<VistaDetalle>({
              tipo,
              detalle: leerProblema(error, 'No se pudo cargar la solicitud.').detalle,
            });
          }),
          startWith(CARGANDO),
        ),
      ),
    ),
    { initialValue: CARGANDO },
  );

  protected readonly solicitud = computed(() => {
    const vista = this.vista();
    const reciente = this.actualizada();
    if (vista.tipo !== 'datos') return null;
    return reciente?.id === vista.id ? reciente.solicitud : vista.solicitud;
  });
  protected readonly editando = computed(() => this.idEdicion() === this.id());
  protected readonly asignando = computed(() => this.idAsignacion() === this.id());
  protected readonly resolviendo = computed(() => this.idResolucion() === this.id());
  protected readonly pidiendoReasignacion = computed(() => this.idPeticionReasignacion() === this.id());
  protected readonly pidiendoReduccion = computed(() => this.idPeticionCapacidad() === this.id());
  protected readonly esCoordinador = computed(() => this.sesion.perfil()?.roles.includes('COORDINADOR'));
  protected readonly cambiandoPrioridad = computed(() => this.idCambioPrioridad() === this.id());
  protected readonly cancelando = computed(() => this.idCancelacion() === this.id());
  protected readonly puedeCancelar = computed(() => {
    const estado = this.solicitud()?.estado;
    return this.esCoordinador() &&
      (estado === 'PENDIENTE' || estado === 'ASIGNADA' || estado === 'EN_PROCESO' || estado === 'REABIERTA');
  });
  protected readonly decision = computed(() => {
    const pendiente = this.decisionPendiente();
    return pendiente?.id === this.id() ? pendiente : null;
  });
  protected readonly pasos = computed<EstadoSolicitud[]>(() => {
    const actual = this.solicitud()?.estado;
    if (actual === 'CANCELADA') return ['CANCELADA'];
    return estadosSolicitud.filter((estado) => estado !== 'CANCELADA' &&
      estado !== (actual === 'REABIERTA' ? 'CERRADA' : 'REABIERTA'));
  });
  protected readonly eventosRecientes = computed(() => {
    const vista = this.vista();
    return vista.tipo === 'datos' && vista.actividad.tipo === 'datos'
      ? [...vista.actividad.eventos].reverse()
      : [];
  });
  protected readonly notaSeguimiento = computed(() => {
    const estado = this.solicitud()?.estado;
    if (estado !== 'RESUELTA' && estado !== 'CERRADA' && estado !== 'REABIERTA') return null;
    const hito = estado === 'CERRADA' ? 'RESUELTA' : estado;
    const evento = this.eventosRecientes().find((item) => item.tipo === 'ESTADO' && item.estadoNuevo === hito);
    return evento?.mensaje?.trim() ? evento : null;
  });
  protected readonly puedeDecidir = computed(() => {
    const vista = this.vista();
    const solicitud = this.solicitud();
    return vista.tipo === 'datos' && vista.actividad.tipo === 'datos' &&
      solicitud?.estado === 'RESUELTA' && solicitud.esSolicitante &&
      Number.isInteger(solicitud.revisionResolucion);
  });
  protected readonly puedeAsignar = computed(() => {
    const solicitud = this.solicitud();
    return solicitud && this.esCoordinador() &&
      ((solicitud.estado === 'PENDIENTE' && !solicitud.responsable) || solicitud.reasignacionPendienteId != null);
  });
  protected readonly siguiente = computed(() => {
    const solicitud = this.solicitud();
    return solicitud?.puedeCambiarEstado && typeof solicitud.puedeComentar === 'boolean'
      ? siguienteEstado[solicitud.estado] : null;
  });

  constructor() {
    afterRenderEffect(() => {
      const bandeja = this.bandeja();
      const aConfirmacion = this.fragmento() === 'responder-solucion';
      if (!aConfirmacion && bandeja !== '/buscar' && bandeja !== '/notificaciones') {
        this.enlaceAtendido = null;
        return;
      }

      const enlace = this.id() + (aConfirmacion ? '#responder-solucion' : bandeja);
      if (this.enlaceAtendido === enlace) return;
      const destino = aConfirmacion ? this.respuestaSolucion() : this.tituloDetalle();
      if (destino) {
        this.enlaceAtendido = enlace;
        destino.nativeElement.focus();
      }
    });
  }

  private enfocarAlRenderizar(selector: string): void {
    afterNextRender(
      { write: () => this.elemento.nativeElement.querySelector<HTMLElement>(selector)?.focus() },
      { injector: this.injector },
    );
  }

  protected actualizarActividad(): void {
    this.recargaActividad.next();
  }

  protected reintentar(): void {
    this.decisionPendiente.set(null);
    this.idPeticionReasignacion.set(null);
    this.idPeticionCapacidad.set(null);
    this.idCancelacion.set(null);
    this.idCambioPrioridad.set(null);
    this.actualizada.set(null);
    this.recargar.next();
  }

  protected abrirCambioPrioridad(): void {
    if (!this.puedeCancelar() || this.ocupado()) return;
    this.problema.set(null);
    this.confirmacion.set('');
    this.idCambioPrioridad.set(this.id());
    this.enfocarAlRenderizar('#nivel-prioridad');
  }

  protected cerrarCambioPrioridad(): void {
    this.idCambioPrioridad.set(null);
    this.problema.set(null);
    this.enfocarAlRenderizar('#abrir-prioridad');
  }

  protected cambiarPrioridad(valor: string, motivo: string): void {
    const solicitud = this.solicitud();
    if (!solicitud || !this.cambiandoPrioridad() || !this.puedeCancelar() || this.ocupado()) return;
    const prioridad = prioridadesSolicitud.find((nivel) => nivel === valor);
    if (!prioridad || solicitud.prioridad === prioridad) {
      this.problema.set({ detalle: 'Selecciona una prioridad diferente.', campos: {} });
      return;
    }
    const texto = motivo.trim();
    if (!texto) {
      this.problema.set({ detalle: 'Escribe el motivo del cambio de prioridad.', campos: {} });
      return;
    }
    this.guardar(this.api.cambiarPrioridad(this.id(), { prioridad, motivo: texto }), 'prioridad');
  }

  protected abrirCancelacion(): void {
    if (!this.puedeCancelar() || this.ocupado()) return;
    this.problema.set(null);
    this.confirmacion.set('');
    this.motivoCancelacion.set('');
    this.idCancelacion.set(this.id());
  }

  protected cerrarCancelacion(): void {
    this.idCancelacion.set(null);
    this.problema.set(null);
  }

  protected seleccionarMotivoCancelacion(valor: string): void {
    this.motivoCancelacion.set(motivosCancelacion.find((motivo) => motivo === valor) ?? '');
  }

  protected cancelarSolicitud(justificacion: string, originalId?: string): void {
    const motivo = this.motivoCancelacion();
    if (!this.cancelando() || !this.puedeCancelar() || this.ocupado() || !motivo) return;
    const texto = justificacion.trim();
    if (!texto) {
      this.problema.set({ detalle: 'Escribe la justificación de la cancelación.', campos: {} });
      return;
    }
    this.guardar(this.api.cancelar(this.id(), motivo, texto, originalId), 'cancelacion');
  }

  protected abrirAsignacion(): void {
    this.confirmacion.set('');
    this.problema.set(null);
    this.idAsignacion.set(this.id());
  }

  protected cerrarAsignacion(): void {
    this.idAsignacion.set(null);
  }

  protected mostrarAsignacion(solicitud: Solicitud): void {
    if (!this.asignando()) return;
    const reasignada = this.solicitud()?.reasignacionPendienteId != null;
    this.actualizada.set({ id: this.id(), solicitud });
    this.cerrarAsignacion();
    this.confirmacion.set(reasignada ? 'Solicitud reasignada.' : 'Solicitud asignada.');
    this.reintentar();
  }

  protected abrirEdicion(): void {
    if (!this.solicitud()?.puedeEditar || this.ocupado()) return;
    this.problema.set(null);
    this.confirmacion.set('');
    this.idEdicion.set(this.id());
    this.enfocarAlRenderizar('#solicitud-titulo');
  }

  protected cerrarEdicion(): void {
    this.idEdicion.set(null);
    this.problema.set(null);
    this.enfocarAlRenderizar('#editar-solicitud');
  }

  protected editar(datos: DatosSolicitud): void {
    const actual = this.solicitud();
    if (!actual || this.ocupado()) return;

    const cambios: Partial<DatosSolicitud> = {};
    if (datos.titulo !== actual.titulo) cambios.titulo = datos.titulo;
    if (datos.descripcion !== actual.descripcion) cambios.descripcion = datos.descripcion;
    if (actual.estado === 'PENDIENTE' && datos.categoria && datos.categoria !== actual.categoria?.codigo) {
      cambios.categoria = datos.categoria;
    }
    if (Object.keys(cambios).length === 0) {
      this.problema.set({ detalle: 'Cambia algún campo para guardar.', campos: {} });
      return;
    }

    this.guardar(this.api.editar(this.id(), cambios), 'edicion');
  }

  protected avanzar(): void {
    const destino = this.siguiente();
    if (!destino || this.ocupado() || this.editando()) return;
    if (destino === 'RESUELTA') {
      this.problema.set(null);
      this.confirmacion.set('');
      this.idResolucion.set(this.id());
      this.enfocarAlRenderizar('#solucion');
      return;
    }
    this.guardar(this.api.cambiarEstado(this.id(), destino), 'estado');
  }

  protected cancelarResolucion(): void {
    this.idResolucion.set(null);
    this.problema.set(null);
    this.enfocarAlRenderizar('#accion-atencion');
  }

  protected resolver(solucion: string): void {
    if (this.siguiente() !== 'RESUELTA' || !this.resolviendo() || this.ocupado()) return;
    const texto = solucion.trim();
    if (!texto) {
      this.problema.set({ detalle: 'Escribe la solución antes de resolver la solicitud.', campos: {} });
      return;
    }
    this.guardar(this.api.cambiarEstado(this.id(), 'RESUELTA', texto), 'estado');
  }

  protected comentar(mensaje: string): void {
    if (!this.solicitud()?.puedeComentar || this.ocupado()) return;
    const texto = mensaje.trim();
    if (!texto) {
      this.problema.set({ detalle: 'Escribe un comentario antes de enviarlo.', campos: {} });
      return;
    }
    this.guardar(this.api.comentar(this.id(), texto), 'comentario');
  }

  protected abrirDecision(estado: DecisionResolucion): void {
    const solicitud = this.solicitud();
    if (!solicitud || !this.puedeDecidir() || this.ocupado()) return;
    if (estado === 'REABIERTA' && !solicitud.responsable) return;
    this.problema.set(null);
    this.confirmacion.set('');
    this.decisionPendiente.set({ id: this.id(), estado, revisionResolucion: solicitud.revisionResolucion });
    this.enfocarAlRenderizar(estado === 'REABIERTA' ? '#motivo' : '#confirmar-cierre');
  }

  protected cancelarDecision(): void {
    const destino = this.decision()?.estado === 'REABIERTA' ? '#abrir-reapertura' : '#responder-solucion';
    this.decisionPendiente.set(null);
    this.problema.set(null);
    this.enfocarAlRenderizar(destino);
  }

  protected enviarDecision(motivo?: string): void {
    const decision = this.decision();
    if (!decision || !this.puedeDecidir() || this.ocupado()) return;
    const texto = motivo?.trim();
    if (decision.estado === 'REABIERTA' && !texto) {
      this.problema.set({ detalle: 'Escribe qué problema continúa para reabrir la solicitud.', campos: {} });
      return;
    }
    this.guardar(this.api.decidir(decision.id, decision.estado, decision.revisionResolucion, texto), 'estado');
  }

  protected abrirPeticionReasignacion(): void {
    this.problema.set(null);
    this.confirmacion.set('');
    this.idPeticionReasignacion.set(this.id());
    this.enfocarAlRenderizar('#motivo-reasignacion');
  }

  protected cancelarPeticionReasignacion(): void {
    this.idPeticionReasignacion.set(null);
    this.problema.set(null);
    this.enfocarAlRenderizar('#pedir-reasignacion');
  }

  protected pedirReasignacion(motivo: string): void {
    if (!this.solicitud()?.puedePedirReasignacion || this.ocupado()) return;
    const texto = motivo.trim();
    if (!texto) {
      this.problema.set({ detalle: 'Escribe el motivo antes de pedir la reasignación.', campos: {} });
      return;
    }
    this.guardar(this.api.pedirReasignacion(this.id(), texto), 'reasignacion');
  }

  protected abrirReduccion(): void {
    this.problema.set(null);
    this.confirmacion.set('');
    this.idPeticionCapacidad.set(this.id());
  }

  protected cancelarReduccion(): void {
    this.idPeticionCapacidad.set(null);
    this.problema.set(null);
  }

  protected pedirReduccion(limite: string, motivo: string): void {
    if (!this.pidiendoReduccion() || this.ocupado()) return;
    const texto = motivo.trim();
    if (!texto) {
      this.problema.set({ detalle: 'Explica por qué este caso necesita más capacidad.', campos: {} });
      return;
    }
    this.guardar(this.api.pedirReduccionCapacidad(this.id(), Number(limite), texto), 'capacidad');
  }

  protected decidirReduccion(id: number, aprobada: boolean): void {
    if (!this.esCoordinador() || this.ocupado()) return;
    this.guardar(this.api.decidirReduccionCapacidad(this.id(), id, aprobada), 'capacidad');
  }

  private guardar(peticion: Observable<Solicitud | void>, operacion: OperacionDetalle): void {
    const id = this.id();
    this.ocupado.set(operacion);
    this.problema.set(null);
    this.confirmacion.set('');
    peticion
      .pipe(
        takeUntilDestroyed(this.destroy),
        finalize(() => this.ocupado.set(null)),
      )
      .subscribe({
        next: (solicitud) => {
          if (id !== this.id()) return;
          this.idEdicion.set(null);
          this.idResolucion.set(null);
          if (operacion === 'prioridad' && solicitud) {
            this.actualizada.set({ id, solicitud });
            this.idCambioPrioridad.set(null);
            this.confirmacion.set('Prioridad actualizada.');
            this.actualizarActividad();
            this.enfocarAlRenderizar('#abrir-prioridad');
          } else if (operacion === 'edicion' && solicitud) {
            this.actualizada.set({ id, solicitud });
            this.confirmacion.set('Cambios guardados.');
          } else {
            switch (operacion) {
              case 'comentario': this.confirmacion.set('Comentario publicado.'); break;
              case 'reasignacion': this.confirmacion.set('Petición de reasignación registrada.'); break;
              case 'capacidad':
                this.confirmacion.set(!solicitud || !solicitud.reduccionCapacidad ? 'Reducción rechazada.' :
                  solicitud.reduccionCapacidad.aprobada ? 'Reducción aprobada.' : 'Reducción solicitada.');
                break;
              default: this.confirmacion.set(this.mensajeCambio(solicitud ? solicitud.estado : null));
            }
            this.reintentar();
          }
        },
        error: (error: unknown) => {
          if (id !== this.id()) return;
          if (
            operacion !== 'cancelacion' &&
            error instanceof HttpErrorResponse &&
            (error.status === 409 || error.status === 404)
          ) {
            this.idEdicion.set(null);
            this.idResolucion.set(null);
            this.reintentar();
          }
          this.problema.set(leerProblema(error, 'No se pudo guardar el cambio.'));
        },
      });
  }

  private mensajeCambio(estado: EstadoSolicitud | null): string {
    switch (estado) {
      case 'RESUELTA': return 'Solicitud resuelta.';
      case 'CERRADA': return 'Solución confirmada. Solicitud cerrada.';
      case 'REABIERTA': return 'Solicitud reabierta.';
      case 'CANCELADA': return 'Solicitud cancelada.';
      default: return 'Atención iniciada.';
    }
  }
}
