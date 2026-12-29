import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpClient, HttpParams } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import {
  BehaviorSubject, Observable, catchError, combineLatest, distinctUntilChanged, map, of, startWith,
  switchMap, tap,
} from 'rxjs';
import { leerProblema } from '../solicitudes/solicitudes-api';

interface Carga {
  id: string;
  nombre: string;
  disponible: boolean;
  solicitudesActivas: number;
  limite: number;
}

const estadosCarga = {
  disponible: 'Disponible',
  completo: 'Cupo completo',
  excedido: 'Sobre el cupo',
  indisponible: 'Indisponible',
} as const;

interface Mediana {
  casos: number;
  horas: number | null;
}

interface Tiempos {
  primeraAsignacion: Mediana;
  primeraResolucion: Mediana;
  volumen: { creadas: number; resueltasPrimeraVez: number; cerradas: number };
}

interface Periodo {
  desde: string;
  hasta: string;
}

function ultimos30Dias(): Periodo {
  const inicio = new Date();
  const hasta = inicio.toISOString().slice(0, 10);
  inicio.setUTCDate(inicio.getUTCDate() - 29);
  return { desde: inicio.toISOString().slice(0, 10), hasta };
}

function leerPeriodo(params: ParamMap, porDefecto: Periodo): Periodo {
  return { desde: params.get('desde') ?? porDefecto.desde, hasta: params.get('hasta') ?? porDefecto.hasta };
}

const CARGANDO = { tipo: 'cargando' } as const;
type Estado<T> = typeof CARGANDO | { tipo: 'datos'; datos: T } | { tipo: 'error'; detalle: string };

function estadoDe<T>(peticion: Observable<T>, mensaje: string): Observable<Estado<T>> {
  return peticion.pipe(
    map((datos): Estado<T> => ({ tipo: 'datos', datos })),
    catchError((error: unknown) => of<Estado<T>>({ tipo: 'error', detalle: leerProblema(error, mensaje).detalle })),
    startWith(CARGANDO),
  );
}

@Component({
  imports: [DatePipe, DecimalPipe, ReactiveFormsModule, RouterLink],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Dashboard {
  protected readonly estadosCarga = estadosCarga;
  private readonly http = inject(HttpClient);
  private readonly ruta = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly recargaCarga = new BehaviorSubject<void>(undefined);
  private readonly recargaTiempos = new BehaviorSubject<void>(undefined);
  private readonly porDefecto = ultimos30Dias();
  private readonly inicial = leerPeriodo(this.ruta.snapshot.queryParamMap, this.porDefecto);
  protected readonly periodo = inject(FormBuilder).nonNullable.group({
    desde: [this.inicial.desde, [Validators.required, Validators.pattern(/^(?!0000)\d{4}-\d{2}-\d{2}$/)]],
    hasta: [this.inicial.hasta, [Validators.required, Validators.pattern(/^(?!0000)\d{4}-\d{2}-\d{2}$/)]],
  });

  private readonly seleccionado = this.ruta.queryParamMap.pipe(
    map((params) => leerPeriodo(params, this.porDefecto)),
    distinctUntilChanged((a, b) => a.desde === b.desde && a.hasta === b.hasta),
    tap((periodo) => this.periodo.reset(periodo)),
  );

  protected readonly carga = toSignal(this.recargaCarga.pipe(
    switchMap(() => estadoDe(this.http.get<Carga[]>('/api/coordinacion/carga'), 'No pudimos cargar los cupos.')),
  ), { initialValue: CARGANDO });

  protected readonly tiempos = toSignal(combineLatest([this.seleccionado, this.recargaTiempos]).pipe(
    switchMap(([periodo]) => {
      const params = new HttpParams().set('desde', periodo.desde).set('hasta', periodo.hasta);
      return estadoDe(this.http.get<Tiempos>('/api/coordinacion/tiempos', { params }).pipe(
        map(({ primeraAsignacion, primeraResolucion, volumen }) => ({
          periodo,
          indicadores: [
            { nombre: 'Mediana hasta primera asignación', mediana: primeraAsignacion },
            { nombre: 'Mediana hasta primera resolución', mediana: primeraResolucion },
          ],
          volumen: [
            { nombre: 'Solicitudes creadas', total: volumen.creadas,
              parametros: { creadaDesde: periodo.desde, creadaHasta: periodo.hasta } },
            { nombre: 'Resueltas por primera vez', total: volumen.resueltasPrimeraVez,
              parametros: { hito: 'PRIMERA_RESOLUCION', hitoDesde: periodo.desde, hitoHasta: periodo.hasta } },
            { nombre: 'Solicitudes cerradas', total: volumen.cerradas,
              parametros: { hito: 'CIERRE', hitoDesde: periodo.desde, hitoHasta: periodo.hasta } },
          ],
        })),
      ), 'No pudimos cargar los indicadores del período.');
    }),
  ), { initialValue: CARGANDO });

  protected aplicarPeriodo(): void {
    this.periodo.markAllAsTouched();
    const { desde, hasta } = this.periodo.getRawValue();
    if (this.periodo.invalid || desde > hasta) return;
    void this.router.navigate([], { relativeTo: this.ruta, queryParams: { desde, hasta } });
  }

  protected actualizarCarga(): void {
    this.recargaCarga.next();
  }

  protected reintentarTiempos(): void {
    this.recargaTiempos.next();
  }

  protected estadoCarga(carga: Carga): keyof typeof estadosCarga {
    if (!carga.disponible) return 'indisponible';
    if (carga.solicitudesActivas > carga.limite) return 'excedido';
    if (carga.solicitudesActivas === carga.limite) return 'completo';
    return 'disponible';
  }
}
