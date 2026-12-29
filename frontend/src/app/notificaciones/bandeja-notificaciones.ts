import { ChangeDetectionStrategy, Component, ElementRef, afterNextRender, inject, signal, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { Subject, combineLatest, distinctUntilChanged, finalize, map, merge, switchMap, timer } from 'rxjs';
import { ListaAvisos } from './lista-avisos';
import { NotificacionesApi } from './notificaciones-api';

@Component({
  selector: 'app-bandeja-notificaciones',
  imports: [ListaAvisos],
  templateUrl: './bandeja-notificaciones.html',
  styleUrl: './bandeja-notificaciones.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class BandejaNotificaciones {
  private readonly api = inject(NotificacionesApi);
  private readonly ruta = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly titulo = viewChild<ElementRef<HTMLElement>>('titulo');
  private readonly recarga = new Subject<void>();
  private readonly paginas = this.ruta.queryParamMap.pipe(
    map((params) => Number(params.get('pagina'))),
    map((pagina) => Number.isInteger(pagina) && pagina > 0 && pagina <= 2147483647 ? pagina : 0),
    distinctUntilChanged(),
  );
  protected readonly guardando = signal(false);
  protected readonly problema = signal('');
  protected readonly vista = toSignal(
    combineLatest([this.paginas, merge(timer(0, 30000), this.api.cambios, this.recarga)])
      .pipe(switchMap(([pagina]) => this.api.consultar(pagina, 20))),
    { initialValue: { tipo: 'cargando' } as const },
  );

  constructor() {
    afterNextRender({ write: () => this.titulo()?.nativeElement.focus() });
  }

  protected actualizar(): void {
    this.recarga.next();
  }

  protected irPagina(pagina: number): void {
    void this.router.navigate([], { relativeTo: this.ruta, queryParams: { pagina: pagina || null } });
  }

  protected marcarTodas(): void {
    if (this.guardando()) return;
    this.guardando.set(true);
    this.problema.set('');
    this.api.marcarTodasLeidas().pipe(finalize(() => this.guardando.set(false))).subscribe({
      error: () => this.problema.set('No se pudieron marcar las notificaciones como leídas.'),
    });
  }
}
