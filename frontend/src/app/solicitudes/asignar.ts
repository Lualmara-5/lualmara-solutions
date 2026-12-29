import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { takeUntilDestroyed, toSignal } from '@angular/core/rxjs-interop';
import { Subject, catchError, finalize, map, of, startWith, switchMap } from 'rxjs';
import {
  CandidatoResponsable, CategoriaSolicitud, PrioridadSolicitud, Solicitud, SolicitudesApi,
  leerProblema, nombrePrioridad, prioridadesSolicitud,
} from './solicitudes-api';

type VistaCandidatos =
  | { tipo: 'inicial' | 'cargando' }
  | { tipo: 'error'; detalle: string }
  | { tipo: 'datos'; cuentas: CandidatoResponsable[] };

@Component({
  selector: 'app-asignar-solicitud',
  templateUrl: './asignar.html',
  styleUrl: './asignar.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Asignar implements OnInit {
  readonly solicitud = input.required<Solicitud>();
  readonly confirmada = output<Solicitud>();
  readonly cancelada = output<void>();

  private readonly api = inject(SolicitudesApi);
  private readonly destroy = inject(DestroyRef);
  private readonly consultarCandidatos = new Subject<string>();

  protected readonly categorias = signal<CategoriaSolicitud[]>([]);
  protected readonly categoria = signal('');
  protected readonly responsable = signal('');
  protected readonly prioridades = prioridadesSolicitud;
  protected readonly nombresPrioridad = nombrePrioridad;
  private readonly prioridadElegida = signal<PrioridadSolicitud | null>(null);
  protected readonly prioridad = computed(() => this.prioridadElegida() ?? this.solicitud().prioridad);
  protected readonly cambiaPrioridad = computed(() => this.prioridad() !== this.solicitud().prioridad);
  protected readonly cargando = signal(false);
  protected readonly enviando = signal(false);
  protected readonly problema = signal('');
  protected readonly candidatos = toSignal(
    this.consultarCandidatos.pipe(
      switchMap((codigo) =>
        codigo
          ? this.api.candidatos(String(this.solicitud().id), codigo, this.solicitud().reasignacionPendienteId).pipe(
              map((cuentas): VistaCandidatos => ({ tipo: 'datos', cuentas })),
              catchError((error: unknown) => of<VistaCandidatos>({
                tipo: 'error',
                detalle: leerProblema(error, 'No se pudieron cargar los responsables.').detalle,
              })),
              startWith<VistaCandidatos>({ tipo: 'cargando' }),
            )
          : of<VistaCandidatos>({ tipo: 'inicial' }),
      ),
    ),
    { initialValue: { tipo: 'inicial' } as VistaCandidatos },
  );

  ngOnInit(): void {
    this.cargar();
  }

  protected cargar(): void {
    this.cargando.set(true);
    this.problema.set('');
    this.api.categorias()
      .pipe(takeUntilDestroyed(this.destroy), finalize(() => this.cargando.set(false)))
      .subscribe({
        next: (categorias) => {
          this.categorias.set(categorias);
          this.revisar(this.solicitud().categoria?.codigo ?? '');
        },
        error: (error: unknown) => this.problema.set(leerProblema(error, 'No se pudo cargar el catálogo.').detalle),
      });
  }

  protected revisar(codigo: string): void {
    this.categoria.set(codigo);
    this.responsable.set('');
    this.problema.set('');
    this.consultarCandidatos.next(codigo);
  }

  protected seleccionarPrioridad(valor: string): void {
    this.prioridadElegida.set(this.prioridades.find((nivel) => nivel === valor) ?? null);
  }

  protected confirmar(motivo: string): void {
    if (this.enviando() || !this.categoria() || !this.responsable()) return;
    const cambio = this.cambiaPrioridad() ? { prioridad: this.prioridad(), motivo: motivo.trim() } : undefined;
    if (cambio && !cambio.motivo) {
      this.problema.set('Escribe el motivo del cambio de prioridad.');
      return;
    }
    this.enviando.set(true);
    this.problema.set('');
    this.api.asignar(String(this.solicitud().id), this.categoria(), this.responsable(),
      this.solicitud().reasignacionPendienteId, cambio)
      .pipe(takeUntilDestroyed(this.destroy), finalize(() => this.enviando.set(false)))
      .subscribe({
        next: (actualizada) => this.confirmada.emit(actualizada),
        error: (error: unknown) => {
          this.revisar(this.categoria());
          this.problema.set(leerProblema(error, 'No se pudo asignar la solicitud.').detalle);
        },
      });
  }
}
