import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Subject, catchError, map, of, tap } from 'rxjs';

export const textosAviso = {
  SOLICITUD_CREADA: 'Nueva solicitud por revisar',
  ASIGNADA: 'Solicitud asignada',
  REASIGNADA: 'Solicitud reasignada',
  REASIGNACION_SOLICITADA: 'Petición de reasignación',
  REDUCCION_SOLICITADA: 'Petición de reducción de cupos',
  REDUCCION_APROBADA: 'Reducción de cupos aprobada',
  REDUCCION_RECHAZADA: 'Reducción de cupos rechazada',
  COMENTARIO_NUEVO: 'Nuevo comentario',
  ADJUNTO_NUEVO: 'Nuevo adjunto',
  ACTIVIDAD_NUEVA: 'Nueva actividad',
  PRIORIDAD_ALTA: 'La prioridad subió a Alta',
  PRIORIDAD_CRITICA: 'La prioridad subió a Crítica',
  SOLUCION_REGISTRADA: 'Solución pendiente de confirmar',
  RECORDATORIO_SOLUCION_3: 'Recordatorio de confirmación · 3 días hábiles',
  RECORDATORIO_SOLUCION_7: 'Recordatorio de confirmación · 7 días hábiles',
  REABIERTA: 'Solicitud reabierta',
  CERRADA: 'Solución confirmada',
  CANCELADA: 'Solicitud cancelada',
} as const;

export interface Notificacion {
  id: number;
  solicitudId: number;
  tipo: keyof typeof textosAviso;
  fecha: string;
  leida: boolean;
  cantidad: number;
}

export interface PaginaNotificaciones {
  contenido: Notificacion[];
  noLeidas: number;
  totalElementos: number;
  pagina: number;
  tamano: number;
}

export type VistaNotificaciones =
  | { tipo: 'cargando' }
  | { tipo: 'error' }
  | { tipo: 'datos'; pagina: PaginaNotificaciones };

@Injectable({ providedIn: 'root' })
export class NotificacionesApi {
  private readonly http = inject(HttpClient);
  private readonly ruta = '/api/notificaciones';
  private readonly lecturas = new Subject<void>();
  readonly cambios = this.lecturas.asObservable();

  consultar(pagina: number, tamano: number) {
    const params = new HttpParams().set('pagina', pagina).set('tamano', tamano);
    return this.http.get<PaginaNotificaciones>(this.ruta, { params }).pipe(
      map((datos): VistaNotificaciones => ({ tipo: 'datos', pagina: datos })),
      catchError(() => of<VistaNotificaciones>({ tipo: 'error' })),
    );
  }

  marcarLeida(id: number) {
    return this.http.post<void>(this.ruta + '/' + id + '/lectura', null)
      .pipe(tap(() => this.lecturas.next()));
  }

  marcarTodasLeidas() {
    return this.http.post<void>(this.ruta + '/lectura', null)
      .pipe(tap(() => this.lecturas.next()));
  }
}
