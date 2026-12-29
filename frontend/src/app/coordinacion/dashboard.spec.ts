import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { Dashboard } from './dashboard';

describe('Dashboard de coordinación', () => {
  it('distingue el cupo vigente y prioriza la indisponibilidad manual al actualizar la carga', () => {
    const parametros = convertToParamMap({ desde: '2026-12-01', hasta: '2026-12-29' });
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: { queryParamMap: of(parametros), snapshot: { queryParamMap: parametros } },
        },
      ],
    });
    const fixture = TestBed.createComponent(Dashboard);
    const http = TestBed.inject(HttpTestingController);
    const pantalla = fixture.nativeElement as HTMLElement;
    const carga = [
      { id: '1', nombre: 'Laura', disponible: true, solicitudesActivas: 1, limite: 3 },
      { id: '2', nombre: 'Mateo', disponible: true, solicitudesActivas: 2, limite: 2 },
      { id: '3', nombre: 'Sofía', disponible: true, solicitudesActivas: 3, limite: 2 },
      { id: '4', nombre: 'Diego', disponible: false, solicitudesActivas: 1, limite: 3 },
      { id: '5', nombre: 'Paula', disponible: false, solicitudesActivas: 3, limite: 2 },
    ];
    const estados = () => Array.from(
      pantalla.querySelectorAll('.disponibilidad'),
      (etiqueta) => etiqueta.textContent.trim(),
    );

    fixture.detectChanges();
    http.expectOne('/api/coordinacion/tiempos?desde=2026-12-01&hasta=2026-12-29').flush({
      primeraAsignacion: { horas: 3.4, casos: 1 },
      primeraResolucion: { horas: null, casos: 0 },
      volumen: { creadas: 1, resueltasPrimeraVez: 0, cerradas: 0 },
    });
    http.expectOne('/api/coordinacion/carga').flush(carga);
    fixture.detectChanges();
    expect(estados()).toEqual(['Disponible', 'Cupo completo', 'Sobre el cupo', 'Indisponible', 'Indisponible']);
    expect(pantalla.querySelector('.volumen a')?.getAttribute('href')).toContain('creadaDesde=2026-12-01');

    pantalla.querySelector<HTMLButtonElement>('.cabecera-carga button')!.click();
    http.expectOne('/api/coordinacion/carga').flush([{ ...carga[0], disponible: false }]);
    fixture.detectChanges();
    expect(estados()).toEqual(['Indisponible']);
    expect(pantalla.querySelector('.responsables tbody .mono')?.textContent).toContain('1 / 3');
    http.verify();
  });
});
