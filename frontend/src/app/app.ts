import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { finalize } from 'rxjs';
import { Sesion } from './identidad/sesion';
import { Campana } from './notificaciones/campana';
import { BuscadorSolicitudes } from './solicitudes/buscador-solicitudes';

@Component({
  imports: [RouterLink, RouterLinkActive, RouterOutlet, Campana, BuscadorSolicitudes],
  selector: 'app-root',
  styleUrl: './app.css',
  templateUrl: './app.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class App {
  private readonly sesion = inject(Sesion);
  private readonly router = inject(Router);
  protected readonly perfil = this.sesion.perfil;
  protected readonly menuAbierto = signal(false);

  protected cerrarMenu(): void {
    if (!this.menuAbierto()) return;
    this.menuAbierto.set(false);
    document.querySelector<HTMLButtonElement>('.menu-movil')?.focus();
  }

  protected readonly saliendo = signal(false);
  protected readonly falloSalida = signal(false);
  protected readonly coincidencia = {
    paths: 'exact', queryParams: 'ignored', matrixParams: 'ignored', fragment: 'ignored',
  } as const;

  protected salir(): void {
    if (this.saliendo()) return;
    this.menuAbierto.set(false);
    this.saliendo.set(true);
    this.falloSalida.set(false);
    this.sesion.salir().pipe(finalize(() => this.saliendo.set(false))).subscribe({
      next: () => void this.router.navigate(['/entrar'], { replaceUrl: true }),
      error: () => this.falloSalida.set(true),
    });
  }
}
