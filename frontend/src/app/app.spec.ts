import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { App } from './app';
import { Perfil, Sesion } from './identidad/sesion';

describe('App', () => {
  const cuenta: Perfil = {
    usuario: 'luimartinezra',
    nombre: 'Luis Martínez',
    correo: 'luimartinezra@empresaficticia.com',
    roles: ['TRABAJADOR', 'RESPONSABLE'],
  };

  it('muestra los accesos de los dos roles de una cuenta y permite saltar al contenido', async () => {
    const perfil = signal<Perfil | null>(cuenta);
    await TestBed.configureTestingModule({
      imports: [App],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(), { provide: Sesion, useValue: { perfil } }],
    }).compileComponents();

    const fixture = TestBed.createComponent(App);
    fixture.detectChanges();
    const raiz = fixture.nativeElement as HTMLElement;
    const destinos = Array.from(raiz.querySelectorAll('nav a'), (enlace) => enlace.getAttribute('href'));

    expect(destinos).toEqual(['/solicitudes', '/solicitudes/nueva', '/solicitudes/asignadas']);
    expect(raiz.querySelector('nav a[href="/dashboard"]')).toBeNull();
    expect(raiz.querySelector('.cuenta a')?.getAttribute('href')).toBe('/perfil');
    expect(raiz.querySelector('.cuenta summary')?.getAttribute('aria-label')).toBe('Notificaciones');

    const salto = raiz.querySelector('.salto') as HTMLAnchorElement;
    const contenido = raiz.querySelector('main') as HTMLElement;
    const clic = new MouseEvent('click', { bubbles: true, cancelable: true });
    salto.dispatchEvent(clic);

    expect(clic.defaultPrevented).toBe(true);
    expect(document.activeElement).toBe(contenido);

    perfil.set({ ...cuenta, roles: ['TRABAJADOR', 'COORDINADOR'] });
    fixture.detectChanges();
    expect(raiz.querySelector('nav a[href="/dashboard"]')?.textContent).toContain('Dashboard');
    expect(raiz.querySelector('nav a[href="/usuarios"]')).toBeNull();

    perfil.set({ ...cuenta, roles: ['TRABAJADOR', 'COORDINADOR', 'ADMINISTRADOR'] });
    fixture.detectChanges();
    expect(raiz.querySelector('nav a[href="/usuarios"]')?.textContent).toContain('Usuarios');

    perfil.set(null);
    fixture.detectChanges();
    expect(raiz.querySelector('nav')).toBeNull();
    expect(raiz.querySelector('.cuenta')).toBeNull();
  });
});
