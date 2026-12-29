import { DatePipe, DecimalPipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { ActivatedRoute, ParamMap, Router, RouterLink, RouterLinkActive } from '@angular/router';
import {
  BehaviorSubject,
  catchError,
  combineLatest,
  distinctUntilChanged,
  map,
  of,
  startWith,
  switchMap,
  tap,
} from 'rxjs';
import {
  AmbitoSolicitudes,
  BandejaCoordinacion,
  EstadoSolicitud,
  FiltrosCoordinacion,
  HitoHistorial,
  PaginaSolicitudes,
  PrioridadSolicitud,
  SolicitudesApi,
  estadosSolicitud,
  hitosHistorial,
  leerProblema,
  nombreEstado,
  nombrePrioridad,
  prioridadesSolicitud,
} from './solicitudes-api';

interface Filtros extends Required<FiltrosCoordinacion> {
  estado: EstadoSolicitud | '';
  categoria: string;
  prioridad: PrioridadSolicitud | '';
  prioridadPrimero: boolean;
}

const SIN_FILTROS: Filtros = {
  estado: '',
  categoria: '',
  prioridad: '',
  prioridadPrimero: false,
  q: '',
  responsable: '',
  creadaDesde: '',
  creadaHasta: '',
  hito: '',
  hitoDesde: '',
  hitoHasta: '',
  reasignacionPendiente: false,
  antiguasPrimero: false,
};

function leerConsulta(params: ParamMap, ambito: AmbitoSolicitudes) {
  const pagina = Number(params.get('pagina'));
  const estado = estadosSolicitud.find((opcion) => opcion === params.get('estado')) ?? '';
  const prioridad = prioridadesSolicitud.find((opcion) => opcion === params.get('prioridad')) ?? '';
  const filtros: Filtros = { ...SIN_FILTROS, estado, prioridad, categoria: params.get('categoria') ?? '' };
  filtros.prioridadPrimero = (ambito === 'TODAS' || ambito === 'ASIGNADAS') &&
    params.get('prioridadPrimero') === 'true';
  if (ambito === 'TODAS') {
    filtros.q = params.get('q') ?? '';
    filtros.responsable = params.get('responsable') ?? '';
    filtros.creadaDesde = params.get('creadaDesde') ?? '';
    filtros.creadaHasta = params.get('creadaHasta') ?? '';
    filtros.hito = hitosHistorial.find((hito) => hito === params.get('hito')) ?? '';
    filtros.hitoDesde = params.get('hitoDesde') ?? '';
    filtros.hitoHasta = params.get('hitoHasta') ?? '';
    filtros.reasignacionPendiente = params.get('reasignacionPendiente') === 'true';
    filtros.antiguasPrimero = params.get('antiguasPrimero') === 'true';
  }
  return {
    pagina: Number.isInteger(pagina) && pagina >= 0 ? pagina : 0,
    filtros,
  };
}

const CARGANDO = { tipo: 'cargando' } as const;
type VistaListado =
  | typeof CARGANDO
  | { tipo: 'datos'; pagina: PaginaSolicitudes }
  | { tipo: 'error'; detalle: string };

@Component({
  selector: 'app-listado',
  imports: [DatePipe, DecimalPipe, RouterLink, RouterLinkActive],
  templateUrl: './listado.html',
  styleUrl: './listado.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Listado {
  private readonly api = inject(SolicitudesApi);
  private readonly ruta = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly recargar = new BehaviorSubject<void>(undefined);

  protected readonly ambito = this.ruta.snapshot.data['ambito'] as AmbitoSolicitudes;
  private readonly inicial = leerConsulta(this.ruta.snapshot.queryParamMap, this.ambito);
  protected readonly filtrosVisibles = signal(false);
  protected readonly borrador = signal(this.inicial.filtros);
  private readonly consulta = this.ruta.queryParamMap.pipe(
    map((params) => leerConsulta(params, this.ambito)),
    distinctUntilChanged((a, b) => JSON.stringify(a) === JSON.stringify(b)),
    tap(({ filtros }) => this.borrador.set(filtros)),
  );

  protected readonly estados = estadosSolicitud;
  protected readonly titulo = this.ruta.snapshot.data['titulo'] as string;
  protected readonly nombres = nombreEstado;
  protected readonly prioridades = prioridadesSolicitud;
  protected readonly nombresPrioridad = nombrePrioridad;
  protected readonly accesos: {
    clave: keyof BandejaCoordinacion['pendientes'];
    nombre: string;
    icono: string;
    parametros: Partial<Filtros>;
  }[] = [
    { clave: 'porAsignar', nombre: 'Por asignar', icono: 'ri-tiempo',
      parametros: { estado: 'PENDIENTE', responsable: 'SIN_RESPONSABLE', antiguasPrimero: true } },
    { clave: 'reasignaciones', nombre: 'Reasignaciones pendientes', icono: 'ri-reasignar',
      parametros: { reasignacionPendiente: true, antiguasPrimero: true } },
    { clave: 'porConfirmar', nombre: 'Esperando confirmación', icono: 'ri-confirmar', parametros: { estado: 'RESUELTA' } },
  ];
  protected readonly bandeja = toSignal(this.ambito === 'TODAS' ? this.recargar.pipe(
    switchMap(() => this.api.bandejaCoordinacion().pipe(catchError(() => of(null)))),
  ) : of(undefined));
  protected readonly categorias = toSignal(this.recargar.pipe(
    switchMap(() => this.api.categorias().pipe(catchError(() => of(null)))),
  ));
  protected readonly filtro = toSignal(this.consulta, {
    initialValue: this.inicial,
  });

  protected readonly vista = toSignal(
    combineLatest([this.consulta, this.recargar]).pipe(
      switchMap(([{ pagina, filtros: { estado, categoria, prioridad, prioridadPrimero, ...filtros } }]) =>
        this.api.listar(pagina, 8, estado, this.ambito, categoria, filtros, prioridad, prioridadPrimero).pipe(
          map((resultado): VistaListado => ({ tipo: 'datos', pagina: resultado })),
          catchError((error: unknown) =>
            of<VistaListado>({
              tipo: 'error',
              detalle: leerProblema(error, 'No pudimos cargar las solicitudes.').detalle,
            }),
          ),
          startWith(CARGANDO),
        ),
      ),
    ),
    { initialValue: CARGANDO },
  );

  protected editarFiltro<K extends keyof Filtros>(campo: K, valor: Filtros[K]): void {
    this.borrador.update((actual) => ({ ...actual, [campo]: valor }));
    if (this.ambito !== 'TODAS') {
      this.aplicarFiltros();
    }
  }

  protected editarEstado(valor: string): void {
    this.editarFiltro('estado', this.estados.find((estado) => estado === valor) ?? '');
  }

  protected editarPrioridad(valor: string): void {
    this.editarFiltro('prioridad', this.prioridades.find((prioridad) => prioridad === valor) ?? '');
  }

  protected editarOrden(valor: string): void {
    this.borrador.update((actual) => ({
      ...actual,
      antiguasPrimero: valor === 'antiguas',
      prioridadPrimero: valor === 'prioridad',
    }));
    if (this.ambito !== 'TODAS') {
      this.aplicarFiltros();
    }
  }

  protected editarHito(valor: string): void {
    const hito: HitoHistorial | '' = hitosHistorial.find((opcion) => opcion === valor) ?? '';
    this.borrador.update((actual) => {
      const desde = actual.hito ? actual.hitoDesde : actual.creadaDesde;
      const hasta = actual.hito ? actual.hitoHasta : actual.creadaHasta;
      return {
        ...actual, hito,
        creadaDesde: hito ? '' : desde, creadaHasta: hito ? '' : hasta,
        hitoDesde: hito ? desde : '', hitoHasta: hito ? hasta : '',
      };
    });
  }

  protected aplicarFiltros(evento?: Event): void {
    evento?.preventDefault();
    if (evento) this.filtrosVisibles.set(false);
    const filtros = { ...this.borrador(), q: this.borrador().q.trim() };
    this.borrador.set(filtros);
    void this.router.navigate([], { relativeTo: this.ruta, queryParams: this.parametros(filtros) });
  }

  protected parametros(filtros: Partial<Filtros>) {
    return Object.fromEntries(Object.entries(filtros).filter(([, valor]) => Boolean(valor)));
  }

  protected restaurarBorrador(): void {
    this.borrador.set(this.filtro().filtros);
  }

  protected hayFiltros(): boolean {
    const { antiguasPrimero, prioridadPrimero, ...filtros } = this.filtro().filtros;
    return Object.values(filtros).some(Boolean);
  }

  protected cantidadFiltros(): number {
    const { hito, hitoDesde, hitoHasta, creadaDesde, creadaHasta, ...filtros } = this.filtro().filtros;
    const periodo = Boolean(hito || hitoDesde || hitoHasta || creadaDesde || creadaHasta);
    return Object.values(filtros).filter(Boolean).length + Number(periodo);
  }

  protected responsableVisible(): boolean {
    return this.bandeja()?.responsables.some(({ id }) => id === this.borrador().responsable) ?? false;
  }

  protected limpiarFiltros(): void {
    this.borrador.set(SIN_FILTROS);
    this.aplicarFiltros();
  }

  protected irPagina(pagina: number): void {
    void this.router.navigate([], {
      relativeTo: this.ruta,
      queryParams: { pagina: pagina === 0 ? null : pagina },
      queryParamsHandling: 'merge',
    });
  }

  protected reintentar(): void {
    this.recargar.next();
  }
}
