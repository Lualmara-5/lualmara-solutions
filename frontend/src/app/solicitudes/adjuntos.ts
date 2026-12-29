import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, Injector, afterNextRender, inject, input, output, signal, viewChild } from '@angular/core';
import { takeUntilDestroyed, toObservable, toSignal } from '@angular/core/rxjs-interop';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { BehaviorSubject, Observable, Subscription, catchError, combineLatest, finalize, map, of, startWith, switchMap } from 'rxjs';
import { AdjuntoSolicitud, AdjuntosSolicitud, Solicitud, SolicitudesApi, leerProblema } from './solicitudes-api';

const CARGANDO = { tipo: 'cargando' } as const;
type VistaAdjuntos = typeof CARGANDO | { tipo: 'datos'; adjuntos: AdjuntosSolicitud } | { tipo: 'error'; detalle: string };
type VistaPrevia =
  | { tipo: 'cargando' | 'error'; archivo: AdjuntoSolicitud }
  | { tipo: 'imagen'; archivo: AdjuntoSolicitud; url: string }
  | { tipo: 'pdf'; archivo: AdjuntoSolicitud; url: SafeResourceUrl };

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
  private readonly sanitizador = inject(DomSanitizer);
  private readonly tituloVistaPrevia = viewChild<ElementRef<HTMLElement>>('tituloVistaPrevia');
  private readonly dialogoVistaPrevia = viewChild<ElementRef<HTMLDialogElement>>('dialogoVistaPrevia');
  private cargaPrevia?: Subscription;
  private urlPrevia?: string;
  private botonVistaPrevia?: HTMLButtonElement;
  protected readonly vistaPrevia = signal<VistaPrevia | null>(null);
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

  constructor() {
    this.destroy.onDestroy(() => this.limpiarVistaPrevia());
  }

  archivoDeEvento(clave: string): AdjuntoSolicitud | undefined {
    const vista = this.vista();
    return vista.tipo === 'datos'
      ? vista.adjuntos.archivos.find((archivo) => clave === 'ADJUNTO_SUBIDO-' + archivo.id)
      : undefined;
  }

  abrirVistaPrevia(archivo: AdjuntoSolicitud, boton: HTMLButtonElement): void {
    this.limpiarVistaPrevia();
    this.botonVistaPrevia = boton;
    this.vistaPrevia.set({ tipo: 'cargando', archivo });
    afterNextRender({
      write: () => {
        this.dialogoVistaPrevia()?.nativeElement.showModal();
        this.tituloVistaPrevia()?.nativeElement.focus();
      },
    }, { injector: this.injector });
    this.cargaPrevia = this.api.contenidoAdjunto(this.solicitud().id, archivo.id).subscribe({
      next: (contenido) => {
        if (!contenido.size || !['image/jpeg', 'image/png', 'application/pdf'].includes(contenido.type)) {
          this.vistaPrevia.set({ tipo: 'error', archivo });
          return;
        }
        this.urlPrevia = URL.createObjectURL(contenido);
        this.vistaPrevia.set(contenido.type === 'application/pdf'
          ? { tipo: 'pdf', archivo, url: this.sanitizador.bypassSecurityTrustResourceUrl(this.urlPrevia) }
          : { tipo: 'imagen', archivo, url: this.urlPrevia });
      },
      error: () => this.vistaPrevia.set({ tipo: 'error', archivo }),
    });
  }

  protected cerrarVistaPrevia(evento?: Event): void {
    evento?.preventDefault();
    const boton = this.botonVistaPrevia;
    this.limpiarVistaPrevia();
    this.enfocarAlRenderizar(() => boton);
  }

  protected errorVistaPrevia(archivo: AdjuntoSolicitud): void {
    this.vistaPrevia.set({ tipo: 'error', archivo });
  }

  private limpiarVistaPrevia(): void {
    this.cargaPrevia?.unsubscribe();
    this.cargaPrevia = undefined;
    if (this.urlPrevia) URL.revokeObjectURL(this.urlPrevia);
    this.urlPrevia = undefined;
    this.botonVistaPrevia = undefined;
    this.vistaPrevia.set(null);
  }

  protected reintentar(): void {
    this.limpiarVistaPrevia();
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
