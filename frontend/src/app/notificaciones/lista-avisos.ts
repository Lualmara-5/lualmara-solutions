import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, input, output, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { Notificacion, NotificacionesApi, textosAviso } from './notificaciones-api';

@Component({
  selector: 'app-lista-avisos',
  imports: [DatePipe, RouterLink],
  templateUrl: './lista-avisos.html',
  styleUrl: './lista-avisos.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ListaAvisos {
  readonly avisos = input.required<Notificacion[]>();
  readonly abrio = output<void>();
  private readonly api = inject(NotificacionesApi);
  protected readonly textos = textosAviso;
  protected readonly avisosDeConfirmacion = new Set<Notificacion['tipo']>([
    'SOLUCION_REGISTRADA', 'RECORDATORIO_SOLUCION_3', 'RECORDATORIO_SOLUCION_7',
  ]);
  protected readonly guardando = signal<ReadonlySet<number>>(new Set());
  protected readonly problema = signal('');

  protected abrir(aviso: Notificacion): void {
    this.marcar(aviso);
    this.abrio.emit();
  }

  protected marcar(aviso: Notificacion): void {
    if (aviso.leida || this.guardando().has(aviso.id)) return;
    this.problema.set('');
    this.guardando.update((ids) => new Set([...ids, aviso.id]));
    this.api.marcarLeida(aviso.id).pipe(
      finalize(() => this.guardando.update((ids) => new Set([...ids].filter((id) => id !== aviso.id)))),
    ).subscribe({ error: () => this.problema.set('No se pudo marcar el aviso como leído.') });
  }
}
