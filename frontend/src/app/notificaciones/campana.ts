import { ChangeDetectionStrategy, Component, ElementRef, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { Subject, merge, switchMap, timer } from 'rxjs';
import { ListaAvisos } from './lista-avisos';
import { NotificacionesApi } from './notificaciones-api';

@Component({
  selector: 'app-campana',
  imports: [RouterLink, ListaAvisos],
  templateUrl: './campana.html',
  styleUrl: './campana.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    '(document:click)': 'cerrarFuera($event.target)',
    '(focusout)': 'cerrarFuera($event.relatedTarget)',
  },
})
export class Campana {
  private readonly api = inject(NotificacionesApi);
  private readonly elemento = inject<ElementRef<HTMLElement>>(ElementRef);
  private readonly recarga = new Subject<void>();
  protected readonly vista = toSignal(
    merge(timer(0, 30000), this.api.cambios, this.recarga).pipe(switchMap(() => this.api.consultar(0, 5))),
    { initialValue: { tipo: 'cargando' } as const },
  );

  protected actualizar(): void {
    this.recarga.next();
  }

  protected cerrarFuera(destino: EventTarget | null): void {
    const raiz = this.elemento.nativeElement;
    if (destino instanceof Node && !raiz.contains(destino)) {
      const panel = raiz.querySelector<HTMLDetailsElement>('details[open]');
      if (panel) panel.open = false;
    }
  }
}
