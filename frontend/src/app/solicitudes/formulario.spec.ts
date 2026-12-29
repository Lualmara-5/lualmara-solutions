import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { Formulario } from './formulario';
import { SolicitudesApi } from './solicitudes-api';

describe('Formulario de solicitud', () => {
  it('requiere título, descripción y categoría al crear', async () => {
    TestBed.configureTestingModule({
      providers: [{
        provide: SolicitudesApi,
        useValue: { categorias: () => of([{ codigo: 'OTROS', nombre: 'Otros / No lo sé' }]) },
      }],
    });
    const fixture = TestBed.createComponent(Formulario);
    const guardar = vi.fn();
    fixture.componentInstance.guardar.subscribe(guardar);
    fixture.detectChanges();

    const panel = fixture.nativeElement as HTMLElement;
    const formulario = panel.querySelector('form') as HTMLFormElement;
    const titulo = panel.querySelector('input') as HTMLInputElement;
    const descripcion = panel.querySelector('textarea') as HTMLTextAreaElement;
    const categoria = panel.querySelector('select') as HTMLSelectElement;

    titulo.value = '  ';
    titulo.dispatchEvent(new Event('input'));
    formulario.dispatchEvent(new Event('submit', { cancelable: true }));
    fixture.detectChanges();
    expect(guardar).not.toHaveBeenCalled();
    expect(titulo.getAttribute('aria-invalid')).toBe('true');

    titulo.value = 'Problema al ingresar';
    descripcion.value = 'El formulario rechaza mis datos.';
    titulo.dispatchEvent(new Event('input'));
    descripcion.dispatchEvent(new Event('input'));
    formulario.dispatchEvent(new Event('submit', { cancelable: true }));
    fixture.detectChanges();
    expect(guardar).not.toHaveBeenCalled();
    expect(categoria.getAttribute('aria-invalid')).toBe('true');

    categoria.value = 'OTROS';
    categoria.dispatchEvent(new Event('change'));
    formulario.dispatchEvent(new Event('submit', { cancelable: true }));
    await fixture.whenStable();

    expect(guardar).toHaveBeenCalledOnce();
    expect(guardar).toHaveBeenCalledWith({
      titulo: 'Problema al ingresar',
      descripcion: 'El formulario rechaza mis datos.',
      categoria: 'OTROS',
    });
  });
});
