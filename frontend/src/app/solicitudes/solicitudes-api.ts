import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { catchError, map, of, shareReplay } from 'rxjs';

export const estadosSolicitud = ['PENDIENTE', 'ASIGNADA', 'EN_PROCESO', 'RESUELTA', 'CERRADA', 'REABIERTA', 'CANCELADA'] as const;
export type EstadoSolicitud = (typeof estadosSolicitud)[number];
export type DecisionResolucion = Extract<EstadoSolicitud, 'CERRADA' | 'REABIERTA'>;
export type AmbitoSolicitudes = 'PROPIAS' | 'TODAS' | 'ASIGNADAS';

export const nombreEstado: Record<EstadoSolicitud, string> = {
  PENDIENTE: 'Pendiente',
  ASIGNADA: 'Asignada',
  EN_PROCESO: 'En proceso',
  RESUELTA: 'Resuelta',
  CERRADA: 'Cerrada',
  REABIERTA: 'Reabierta',
  CANCELADA: 'Cancelada',
};

export const motivosCancelacion = ['DUPLICADA', 'RETIRO_SOLICITADO', 'REGISTRO_ERRONEO', 'FUERA_DE_ALCANCE'] as const;
export type MotivoCancelacion = (typeof motivosCancelacion)[number];
export const nombreMotivoCancelacion: Record<MotivoCancelacion, string> = {
  DUPLICADA: 'Duplicada',
  RETIRO_SOLICITADO: 'Retiro solicitado',
  REGISTRO_ERRONEO: 'Registro erróneo',
  FUERA_DE_ALCANCE: 'Fuera de alcance',
};

export interface DatosSolicitud {
  titulo: string;
  descripcion: string;
  categoria: string;
}

export interface CategoriaSolicitud {
  codigo: string;
  nombre: string;
}

export interface ResponsableSolicitud {
  id: string;
  nombre: string;
}

export interface CandidatoResponsable extends ResponsableSolicitud {
  usuario: string;
  solicitudesActivas: number;
  limite: number;
  recomendado: boolean;
}

export interface ReduccionCapacidad {
  id: number;
  limite: number;
  motivo: string;
  aprobada: boolean;
}

export const prioridadesSolicitud = ['BAJA', 'NORMAL', 'ALTA', 'CRITICA'] as const;
export type PrioridadSolicitud = (typeof prioridadesSolicitud)[number];

export const nombrePrioridad: Record<PrioridadSolicitud, string> = {
  BAJA: 'Baja',
  NORMAL: 'Normal',
  ALTA: 'Alta',
  CRITICA: 'Crítica',
};

export interface CambioPrioridad {
  prioridad: PrioridadSolicitud;
  motivo: string;
}

export interface Solicitud extends Omit<DatosSolicitud, 'categoria'> {
  id: number;
  categoria: CategoriaSolicitud | null;
  responsable: ResponsableSolicitud | null;
  estado: EstadoSolicitud;
  prioridad: PrioridadSolicitud;
  fechaCreacion: string;
  puedeEditar: boolean;
  puedeCambiarEstado: boolean;
  puedeComentar: boolean;
  esSolicitante: boolean;
  revisionResolucion: number;
  reasignacionPendienteId: number | null;
  puedePedirReasignacion: boolean;
  reduccionCapacidad: ReduccionCapacidad | null;
}

export interface EventoSolicitud {
  clave: string;
  tipo: 'ASIGNACION' | 'ESTADO' | 'COMENTARIO' | 'PETICION_REASIGNACION' | 'REASIGNACION' | 'REASIGNACION_CANCELADA'
    | 'PETICION_CAPACIDAD' | 'CAPACIDAD_APROBADA' | 'CAPACIDAD_RECHAZADA' | 'CAPACIDAD_FINALIZADA' | 'CANCELACION'
    | 'CAMBIO_PRIORIDAD' | 'ADJUNTO_SUBIDO' | 'ADJUNTO_RETIRADO';
  autor: string;
  fecha: string;
  mensaje: string | null;
  estadoAnterior: EstadoSolicitud | null;
  estadoNuevo: EstadoSolicitud | null;
  responsable: string | null;
  categoriaAnterior: string | null;
  categoriaAsignada: string | null;
  responsableAnterior: string | null;
  motivoCancelacion: MotivoCancelacion | null;
  solicitudOriginalId: string | null;
  prioridadAnterior?: PrioridadSolicitud | null;
  prioridadNueva?: PrioridadSolicitud | null;
  adjuntoNombre?: string | null;
}

export interface AdjuntoSolicitud {
  id: number;
  nombre: string;
  tamano: number;
  autor: string;
  fecha: string;
  puedeRetirar: boolean;
}

export interface AdjuntosSolicitud {
  puedeSubir: boolean;
  retiroRequiereMotivo: boolean;
  archivos: AdjuntoSolicitud[];
}

export interface ResultadoBusquedaSolicitud {
  id: number;
  titulo: string;
  categoria: string | null;
  estado: EstadoSolicitud;
  prioridad: PrioridadSolicitud;
}

export interface PaginaBusquedaSolicitudes {
  contenido: ResultadoBusquedaSolicitud[];
  pagina: number;
  tamano: number;
  totalElementos: number;
  totalPaginas: number;
}

type RespuestaBusqueda =
  | { tipo: 'datos'; consulta: string; pagina: PaginaBusquedaSolicitudes }
  | { tipo: 'error'; consulta: string; detalle: string };

export interface PaginaSolicitudes {
  contenido: Solicitud[];
  pagina: number;
  tamano: number;
  totalElementos: number;
  totalPaginas: number;
}

export const hitosHistorial = ['PRIMERA_RESOLUCION', 'CIERRE'] as const;
export type HitoHistorial = (typeof hitosHistorial)[number];

export interface FiltrosCoordinacion {
  q?: string;
  responsable?: string;
  creadaDesde?: string;
  creadaHasta?: string;
  hito?: HitoHistorial | '';
  hitoDesde?: string;
  hitoHasta?: string;
  reasignacionPendiente?: boolean;
  antiguasPrimero?: boolean;
}

export interface BandejaCoordinacion {
  pendientes: { porAsignar: number; reasignaciones: number; porConfirmar: number };
  responsables: ResponsableSolicitud[];
}

export interface ProblemaSolicitud {
  detalle: string;
  campos: Partial<Record<keyof DatosSolicitud, string>>;
}

export function leerProblema(error: unknown, defecto: string): ProblemaSolicitud {
  const campos: ProblemaSolicitud['campos'] = {};
  if (error instanceof HttpErrorResponse) {
    if (
      error.status === 0 ||
      error.status === 502 ||
      error.status === 503 ||
      error.status === 504
    ) {
      return { detalle: 'No se pudo conectar con el servicio. Inténtalo de nuevo.', campos };
    }

    const problema = error.error;
    if (Array.isArray(problema?.errores)) {
      for (const campo of problema.errores) {
        if (
          (campo?.campo === 'titulo' || campo?.campo === 'descripcion' || campo?.campo === 'categoria') &&
          typeof campo.mensaje === 'string'
        ) {
          campos[campo.campo as keyof DatosSolicitud] ??= campo.mensaje;
        }
      }
    }
    if (typeof problema?.detail === 'string') {
      return { detalle: problema.detail, campos };
    }
  }
  return { detalle: defecto, campos };
}

@Injectable({ providedIn: 'root' })
export class SolicitudesApi {
  private readonly http = inject(HttpClient);
  private readonly ruta = '/api/solicitudes';
  private readonly catalogo = this.http.get<CategoriaSolicitud[]>('/api/categorias').pipe(shareReplay(1));

  categorias() {
    return this.catalogo;
  }

  listar(
    pagina: number, tamano: number, estado: EstadoSolicitud | '',
    ambito: AmbitoSolicitudes = 'PROPIAS', categoria = '', filtros: FiltrosCoordinacion = {},
    prioridad: PrioridadSolicitud | '' = '', prioridadPrimero = false,
  ) {
    let params = new HttpParams().set('pagina', pagina).set('tamano', tamano);
    if (ambito !== 'PROPIAS') params = params.set('ambito', ambito);
    if (estado) params = params.set('estado', estado);
    if (categoria) params = params.set('categoria', categoria);
    if (prioridad) params = params.set('prioridad', prioridad);
    if (prioridadPrimero) params = params.set('prioridadPrimero', true);
    if (ambito === 'TODAS') {
      for (const [campo, valor] of Object.entries(filtros)) {
        if (valor) params = params.set(campo, valor);
      }
    }
    return this.http.get<PaginaSolicitudes>(this.ruta, { params });
  }

  buscarVisibles(consulta: string, pagina: number, tamano: number) {
    const params = new HttpParams().set('q', consulta).set('pagina', pagina).set('tamano', tamano);
    return this.http.get<PaginaBusquedaSolicitudes>(this.ruta + '/busqueda', { params }).pipe(
      map((respuesta): RespuestaBusqueda => ({ tipo: 'datos', consulta, pagina: respuesta })),
      catchError((error: unknown) => of<RespuestaBusqueda>({
        tipo: 'error',
        consulta,
        detalle: leerProblema(error, 'No se pudo completar la búsqueda.').detalle,
      })),
    );
  }

  bandejaCoordinacion() {
    return this.http.get<BandejaCoordinacion>(this.ruta + '/bandeja-coordinacion');
  }

  consultar(id: string) {
    return this.http.get<Solicitud>(this.ruta + '/' + encodeURIComponent(id));
  }

  candidatos(id: string, categoria: string, reasignacionId?: number | null) {
    let params = new HttpParams().set('categoria', categoria);
    if (reasignacionId != null) params = params.set('reasignacionId', reasignacionId);
    return this.http.get<CandidatoResponsable[]>(this.ruta + '/' + encodeURIComponent(id) + '/responsables', {
      params,
    });
  }

  asignar(
    id: string, categoria: string, responsableId: string, reasignacionId?: number | null,
    cambioPrioridad?: CambioPrioridad,
  ) {
    return this.http.post<Solicitud>(this.ruta + '/' + encodeURIComponent(id) + '/asignacion', {
      categoria,
      responsableId,
      ...(reasignacionId != null ? { reasignacionId } : {}),
      ...(cambioPrioridad ? { cambioPrioridad } : {}),
    });
  }

  pedirReasignacion(id: string, motivo: string) {
    return this.http.post<Solicitud>(this.ruta + '/' + encodeURIComponent(id) + '/pedir-reasignacion', { motivo });
  }

  pedirReduccionCapacidad(id: string, limite: number, motivo: string) {
    return this.http.post<Solicitud>(this.ruta + '/' + encodeURIComponent(id) + '/reduccion-capacidad', { limite, motivo });
  }

  decidirReduccionCapacidad(id: string, reduccionId: number, aprobada: boolean) {
    return this.http.post<Solicitud>(this.ruta + '/' + encodeURIComponent(id) + '/reduccion-capacidad/decision', {
      reduccionId,
      aprobada,
    });
  }

  crear(datos: DatosSolicitud) {
    return this.http.post<Solicitud>(this.ruta, datos);
  }

  editar(id: string, cambios: Partial<DatosSolicitud>) {
    return this.http.patch<Solicitud>(this.ruta + '/' + encodeURIComponent(id), cambios);
  }

  cambiarPrioridad(id: string, cambio: CambioPrioridad) {
    return this.http.patch<Solicitud>(this.ruta + '/' + encodeURIComponent(id) + '/prioridad', cambio);
  }

  adjuntos(id: number) {
    return this.http.get<AdjuntosSolicitud>(this.ruta + '/' + id + '/adjuntos');
  }

  enlaceAdjunto(id: number, adjuntoId: number): string {
    return this.ruta + '/' + id + '/adjuntos/' + adjuntoId;
  }

  contenidoAdjunto(id: number, adjuntoId: number) {
    return this.http.get(this.enlaceAdjunto(id, adjuntoId), { responseType: 'blob' });
  }

  subirAdjunto(id: number, archivo: File) {
    const datos = new FormData();
    datos.append('archivo', archivo);
    return this.http.post<void>(this.ruta + '/' + id + '/adjuntos', datos);
  }

  retirarAdjunto(id: number, adjuntoId: number, motivo: string) {
    return this.http.post<void>(this.enlaceAdjunto(id, adjuntoId) + '/retiro', { motivo });
  }

  historial(id: string) {
    return this.http.get<EventoSolicitud[]>(this.ruta + '/' + encodeURIComponent(id) + '/historial');
  }

  cancelar(id: string, motivo: MotivoCancelacion, justificacion: string, solicitudOriginalId?: string) {
    return this.http.post<Solicitud>(this.ruta + '/' + encodeURIComponent(id) + '/cancelacion', {
      motivo, justificacion, ...(solicitudOriginalId ? { solicitudOriginalId } : {}),
    });
  }

  comentar(id: string, mensaje: string) {
    return this.http.post<void>(this.ruta + '/' + encodeURIComponent(id) + '/comentarios', { mensaje });
  }

  decidir(id: string, estado: DecisionResolucion, revisionResolucion: number, motivo?: string) {
    return this.http.post<Solicitud>(this.ruta + '/' + encodeURIComponent(id) + '/decision', {
      estado,
      revisionResolucion,
      motivo,
    });
  }

  cambiarEstado(id: string, estado: EstadoSolicitud, solucion?: string) {
    return this.http.patch<Solicitud>(this.ruta + '/' + encodeURIComponent(id) + '/estado', {
      estado,
      solucion,
    });
  }
}
