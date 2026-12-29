import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { Detalle } from './detalle';

describe('Detalle de solicitud', () => {
  const ruta = '/api/solicitudes/9';
  const solicitud = {
    id: 9,
    titulo: 'Certificado laboral',
    descripcion: 'Solicitud de prueba.',
    categoria: null,
    responsable: null,
    estado: 'EN_PROCESO',
    prioridad: 'NORMAL',
    fechaCreacion: '2026-12-24T18:00:00Z',
    puedeEditar: false,
    puedeCambiarEstado: true,
  };
  const parametros = convertToParamMap({ id: '9' });
  const sinAdjuntos = { puedeSubir: true, retiroRequiereMotivo: false, archivos: [] };

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: {
            paramMap: of(parametros),
            fragment: of(null),
            queryParamMap: of(convertToParamMap({})),
            snapshot: { paramMap: parametros },
          },
        },
      ],
    });
  });

  it('muestra la solicitud cuando la versión de la API no sirve el historial', () => {
    const fixture = TestBed.createComponent(Detalle);
    const http = TestBed.inject(HttpTestingController);
    const detalle = fixture.nativeElement as HTMLElement;
    fixture.detectChanges();
    http.expectOne(ruta).flush(solicitud);
    fixture.detectChanges();
    expect(detalle.querySelector('h1')?.textContent).toBe(solicitud.titulo);
    expect(detalle.textContent).toContain('Cargando actividad');
    http.expectOne(ruta + '/adjuntos').flush(sinAdjuntos);
    http.expectOne(ruta + '/historial').flush({ detail: 'No static resource api/solicitudes/9/historial' },
      { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();

    expect(detalle.querySelector('h1')?.textContent).toBe(solicitud.titulo);
    expect(detalle.textContent).toContain('El servidor no pudo entregar el historial');
    expect(detalle.textContent).not.toContain('Marcar como resuelta');

    detalle.querySelector<HTMLButtonElement>('.actividad button')?.click();
    http.expectOne(ruta).flush({ ...solicitud, puedeComentar: true, esSolicitante: false });
    http.expectOne(ruta + '/historial').flush([]);
    fixture.detectChanges();
    expect(detalle.textContent).toContain('Aún no hay actividad registrada');
    expect(detalle.textContent).toContain('Marcar como resuelta');
    http.expectOne(ruta + '/adjuntos').flush(sinAdjuntos);
    http.verify();
  });

  it('muestra solicitud no encontrada cuando falla la consulta del detalle con 404', () => {
    const fixture = TestBed.createComponent(Detalle);
    const http = TestBed.inject(HttpTestingController);
    fixture.detectChanges();
    http.expectOne(ruta + '/historial').flush([]);
    http.expectOne(ruta).flush({}, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('h1')?.textContent)
      .toBe('Solicitud no encontrada');
    http.verify();
  });

  it('destaca el hito vigente y ordena la actividad desde lo más reciente', () => {
    const fixture = TestBed.createComponent(Detalle);
    const http = TestBed.inject(HttpTestingController);
    const detalle = fixture.nativeElement as HTMLElement;
    const eventos = [
      { clave: 'ESTADO-1', tipo: 'ESTADO', estadoNuevo: 'RESUELTA', autor: 'Ana',
        fecha: '2026-12-25T10:00:00Z', mensaje: 'Primera solución.' },
      { clave: 'ESTADO-2', tipo: 'ESTADO', estadoNuevo: 'REABIERTA', autor: 'Luis',
        fecha: '2026-12-26T10:00:00Z', mensaje: 'El problema continúa en móvil.' },
    ];

    fixture.detectChanges();
    http.expectOne(ruta).flush({ ...solicitud, estado: 'REABIERTA' });
    http.expectOne(ruta + '/historial').flush(eventos);
    fixture.detectChanges();
    http.expectOne(ruta + '/adjuntos').flush(sinAdjuntos);
    fixture.detectChanges();

    expect(detalle.querySelector('[aria-current="step"]')?.textContent).toContain('Reabierta');
    expect(detalle.querySelector('.nota-seguimiento')?.textContent).toContain(eventos[1].mensaje);
    expect(detalle.querySelector('.eventos li')?.textContent).toContain(eventos[1].mensaje);

    detalle.querySelector<HTMLButtonElement>('.actividad-cabecera button')!.click();
    http.expectOne(ruta).flush({ ...solicitud, estado: 'RESUELTA', esSolicitante: true, revisionResolucion: 2 });
    http.expectOne(ruta + '/historial').flush([...eventos, {
      clave: 'ESTADO-3', tipo: 'ESTADO', estadoNuevo: 'RESUELTA', autor: 'Ana',
      fecha: '2026-12-27T10:00:00Z', mensaje: 'Solución revisada.',
    }]);
    fixture.detectChanges();
    http.expectOne(ruta + '/adjuntos').flush(sinAdjuntos);
    fixture.detectChanges();

    expect(detalle.querySelector('[aria-current="step"]')?.textContent).toContain('Resuelta');
    expect(detalle.querySelector('.nota-seguimiento')?.textContent).toContain('Solución revisada.');
    expect(detalle.querySelector('.eventos li')?.textContent).toContain('Solución revisada.');
    detalle.querySelector<HTMLButtonElement>('.resumen #responder-solucion')!.click();
    fixture.detectChanges();
    const avisoCierre = detalle.querySelector('.resumen #confirmacion-cierre');
    expect(avisoCierre).not.toBeNull();
    expect(avisoCierre?.parentElement?.textContent).toContain('Confirmar y cerrar');
    expect(detalle.querySelector('.seguimiento #confirmacion-cierre')).toBeNull();
    http.verify();
  });
});
