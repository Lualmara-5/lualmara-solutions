import {
  ChangeDetectionStrategy, Component, ElementRef, afterRenderEffect, computed, inject, signal, viewChild,
} from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { of, startWith, switchMap, timer } from 'rxjs';
import { ListaResultadosBusqueda } from './lista-resultados-busqueda';
import { SolicitudesApi } from './solicitudes-api';

@Component({
  selector: 'app-buscador-solicitudes',
  imports: [ListaResultadosBusqueda, RouterLink],
  templateUrl: './buscador-solicitudes.html',
  styleUrl: './buscador-solicitudes.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    '(document:click)': 'cerrarFuera($event.target)',
    '(focusout)': 'cerrarFuera($event.relatedTarget)',
    '(keydown.escape)': 'cerrarConTeclado($event)',
  },
})
export class BuscadorSolicitudes {
  private readonly api = inject(SolicitudesApi);
  private readonly router = inject(Router);
  private readonly raiz = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly campo = viewChild<ElementRef<HTMLInputElement>>('campo');
  private readonly lupa = viewChild<ElementRef<HTMLButtonElement>>('lupa');
  protected readonly texto = signal('');
  protected readonly desplegado = signal(false);
  protected readonly mostrar = signal(false);
  protected readonly consulta = computed(() => this.texto().trim());
  private readonly consultaActiva = computed(() => this.mostrar() ? this.consulta() : '');
  protected readonly vista = toSignal(
    toObservable(this.consultaActiva).pipe(
      switchMap((consulta) => consulta
        ? timer(250).pipe(
            switchMap(() => this.api.buscarVisibles(consulta, 0, 5)),
            startWith({ tipo: 'cargando', consulta } as const),
          )
        : of({ tipo: 'inicial', consulta } as const)),
    ),
    { initialValue: { tipo: 'inicial', consulta: '' } as const },
  );

  constructor() {
    afterRenderEffect(() => {
      if (this.desplegado()) this.campo()?.nativeElement.focus();
    });
  }

  protected escribir(texto: string): void {
    this.texto.set(texto);
    this.mostrar.set(true);
  }

  protected alternar(): void {
    if (this.desplegado()) {
      this.cerrar();
    } else {
      this.desplegado.set(true);
      this.mostrar.set(true);
    }
  }

  protected cerrar(): void {
    this.mostrar.set(false);
    this.desplegado.set(false);
  }

  protected cerrarFuera(destino: EventTarget | null): void {
    if (destino instanceof Node && !this.raiz.nativeElement.contains(destino)) this.cerrar();
  }

  protected cerrarConTeclado(evento: Event): void {
    if (!this.desplegado() && !this.consultaActiva()) return;
    evento.preventDefault();
    const foco = this.desplegado() ? this.lupa() : this.campo();
    foco?.nativeElement.focus();
    this.cerrar();
  }

  protected buscar(evento: Event): void {
    evento.preventDefault();
    const q = this.consulta();
    if (!q) return;
    this.cerrar();
    void this.router.navigate(['/buscar'], { queryParams: { q } });
  }
}
