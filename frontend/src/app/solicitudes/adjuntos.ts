import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, Injector, afterNextRender, inject, input, output, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed, toObservable, toSignal } from '@angular/core/rxjs-interop';
import { BehaviorSubject, Observable, catchError, combineLatest, finalize, map, of, startWith, switchMap } from 'rxjs';
import { AdjuntoSolicitud, AdjuntosSolicitud, Solicitud, SolicitudesApi, leerProblema } from './solicitudes-api';

const CARGANDO = { tipo: 'cargando' } as const;
type VistaAdjuntos = typeof CARGANDO | { tipo: 'datos'; adjuntos: AdjuntosSolicitud } | { tipo: 'error'; detalle: string };

@Component({
  selector: 'app-adjuntos-solicitud',
  imports: [DatePipe, DecimalPipe],
  templateUrl: './adjuntos.html',
  styleUrl: './adjuntos.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Adjuntos {
  readonly solicitud = input.required<Solicitud>();
  readonly cambiaron = output<void>();

  private readonly api = inject(SolicitudesApi);
  private readonly destroy = inject(DestroyRef);
  private readonly injector = inject(Injector);
  private readonly titulo = viewChild<ElementRef<HTMLElement>>('titulo');
  private readonly tituloRetiro = viewChild<ElementRef<HTMLElement>>('tituloRetiro');
  private botonRetiro?: HTMLButtonElement;
  private readonly recarga = new BehaviorSubject<void>(undefined);
  protected readonly ocupado = signal(false);
  protected readonly retiro = signal<AdjuntoSolicitud | null>(null);
  protected readonly problema = signal('');
  protected readonly confirmacion = signal('');
  protected readonly maximoAdjuntos = 5;
  protected readonly bytesPorMb = 1024 * 1024;
  protected readonly vista = toSignal(
    combineLatest([toObservable(this.solicitud), this.recarga]).pipe(
      switchMap(([solicitud]) => this.api.adjuntos(solicitud.id).pipe(
        map((adjuntos): VistaAdjuntos => ({ tipo: 'datos', adjuntos })),
        catchError((error: unknown) => of<VistaAdjuntos>({
          tipo: 'error',
          detalle: leerProblema(error, 'No se pudieron cargar los adjuntos.').detalle,
        })),
        startWith(CARGANDO),
      )),
    ),
    { initialValue: CARGANDO },
  );

  protected reintentar(): void {
    this.recarga.next();
  }

  protected enlace(adjunto: AdjuntoSolicitud): string {
    return this.api.enlaceAdjunto(this.solicitud().id, adjunto.id);
  }

  protected subir(entrada: HTMLInputElement): void {
    if (this.ocupado() || this.retiro()) return;
    const archivo = entrada.files?.[0];
    if (!archivo || !archivo.size || archivo.size > 10 * this.bytesPorMb || !/\.(pdf|jpe?g|png)$/i.test(archivo.name)) {
      this.confirmacion.set('');
      this.problema.set('Selecciona un PDF, JPG, JPEG o PNG con contenido y de hasta 10 MB.');
      return;
    }
    this.guardar(this.api.subirAdjunto(this.solicitud().id, archivo), 'Adjunto subido.');
  }

  protected abrirRetiro(adjunto: AdjuntoSolicitud, boton: HTMLButtonElement): void {
    if (this.ocupado() || !adjunto.puedeRetirar) return;
    this.problema.set('');
    this.confirmacion.set('');
    this.botonRetiro = boton;
    this.retiro.set(adjunto);
    this.enfocarAlRenderizar(() => this.tituloRetiro()?.nativeElement);
  }

  protected cancelarRetiro(): void {
    const boton = this.botonRetiro;
    this.botonRetiro = undefined;
    this.retiro.set(null);
    this.problema.set('');
    this.enfocarAlRenderizar(() => boton);
  }

  protected retirar(motivo: string): void {
    const archivo = this.retiro();
    const actual = this.vista();
    if (!archivo || this.ocupado() || actual.tipo !== 'datos') return;
    const texto = motivo.trim();
    if (actual.adjuntos.retiroRequiereMotivo && !texto) {
      this.problema.set('Escribe el motivo del retiro.');
      return;
    }
    this.guardar(this.api.retirarAdjunto(this.solicitud().id, archivo.id, texto), 'Adjunto retirado.');
  }

  private enfocarAlRenderizar(obtenerElemento: () => HTMLElement | undefined): void {
    afterNextRender({ write: () => obtenerElemento()?.focus() }, { injector: this.injector });
  }

  private guardar(peticion: Observable<void>, mensaje: string): void {
    this.ocupado.set(true);
    this.problema.set('');
    this.confirmacion.set('');
    peticion.pipe(takeUntilDestroyed(this.destroy), finalize(() => this.ocupado.set(false))).subscribe({
      next: () => {
        this.retiro.set(null);
        this.confirmacion.set(mensaje);
        this.botonRetiro = undefined;
        this.enfocarAlRenderizar(() => this.titulo()?.nativeElement);
        this.reintentar();
        this.cambiaron.emit();
      },
      error: (error: unknown) => {
        this.problema.set(leerProblema(error, 'No se pudo completar la operación con el adjunto.').detalle);
        if (error instanceof HttpErrorResponse && (error.status === 404 || error.status === 409)) {
          this.retiro.set(null);
          this.reintentar();
        }
      },
    });
  }
}
