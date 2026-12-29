import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { finalize } from 'rxjs';
import { Disponibilidad, Sesion, nombreRol } from './sesion';

@Component({
  templateUrl: './mi-perfil.html',
  styleUrl: './identidad.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MiPerfil implements OnInit {
  private readonly sesion = inject(Sesion);
  private readonly destroy = inject(DestroyRef);
  protected readonly perfil = this.sesion.perfil;
  protected readonly nombres = nombreRol;
  protected readonly disponibilidad = signal<Disponibilidad | null>(null);
  protected readonly ocupado = signal(false);
  protected readonly problema = signal('');
  protected readonly confirmacion = signal('');

  ngOnInit(): void {
    if (this.perfil()?.roles.includes('RESPONSABLE')) this.cargarDisponibilidad();
  }

  protected cargarDisponibilidad(): void {
    this.ocupado.set(true);
    this.problema.set('');
    this.sesion.disponibilidad().pipe(
      takeUntilDestroyed(this.destroy),
      finalize(() => this.ocupado.set(false)),
    ).subscribe({
      next: (disponibilidad) => this.disponibilidad.set(disponibilidad),
      error: () => this.problema.set('No se pudo cargar tu disponibilidad.'),
    });
  }

  protected cambiarDisponibilidad(): void {
    const actual = this.disponibilidad();
    if (actual === null || this.ocupado()) return;
    this.ocupado.set(true);
    this.problema.set('');
    this.confirmacion.set('');
    this.sesion.cambiarDisponibilidad(!actual.disponible).pipe(
      takeUntilDestroyed(this.destroy),
      finalize(() => this.ocupado.set(false)),
    ).subscribe({
      next: (disponibilidad) => {
        this.disponibilidad.set(disponibilidad);
        this.confirmacion.set('Disponibilidad actualizada.');
      },
      error: () => this.problema.set('No se pudo actualizar tu disponibilidad.'),
    });
  }
}
