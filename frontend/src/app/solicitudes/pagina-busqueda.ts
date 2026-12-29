import { DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, ElementRef, afterNextRender, inject, viewChild } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router } from '@angular/router';
import { BehaviorSubject, combineLatest, distinctUntilChanged, map, of, startWith, switchMap } from 'rxjs';
import { ListaResultadosBusqueda } from './lista-resultados-busqueda';
import { SolicitudesApi } from './solicitudes-api';

@Component({
  selector: 'app-pagina-busqueda',
  imports: [DecimalPipe, ListaResultadosBusqueda],
  templateUrl: './pagina-busqueda.html',
  styleUrl: './pagina-busqueda.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PaginaBusqueda {
  private readonly api = inject(SolicitudesApi);
  private readonly ruta = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly titulo = viewChild<ElementRef<HTMLElement>>('titulo');
  private readonly recarga = new BehaviorSubject<void>(undefined);
  private readonly parametros = this.ruta.queryParamMap.pipe(
    map((params) => {
      const pagina = Number(params.get('pagina'));
      return {
        consulta: params.get('q')?.trim() ?? '',
        pagina: Number.isInteger(pagina) && pagina > 0 && pagina <= 2147483647 ? pagina : 0,
      };
    }),
    distinctUntilChanged((a, b) => a.consulta === b.consulta && a.pagina === b.pagina),
  );
  protected readonly vista = toSignal(
    combineLatest([this.parametros, this.recarga]).pipe(
      switchMap(([{ consulta, pagina }]) => consulta
        ? this.api.buscarVisibles(consulta, pagina, 20).pipe(startWith({ tipo: 'cargando', consulta } as const))
        : of({ tipo: 'inicial', consulta } as const)),
    ),
    { initialValue: { tipo: 'inicial', consulta: '' } as const },
  );

  constructor() {
    afterNextRender({ write: () => this.titulo()?.nativeElement.focus() });
  }

  protected irPagina(pagina: number): void {
    void this.router.navigate([], { relativeTo: this.ruta, queryParams: { pagina: pagina || null }, queryParamsHandling: 'merge' });
  }

  protected reintentar(): void {
    this.recarga.next();
  }
}
