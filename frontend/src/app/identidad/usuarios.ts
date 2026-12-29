import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import { finalize } from 'rxjs';
import { Perfil, Sesion, nombreRol } from './sesion';

interface CuentaResumen extends Perfil {
  id: string;
}

const rolesEditables = ['COORDINADOR', 'RESPONSABLE'] as const;
type RolEditable = (typeof rolesEditables)[number];

@Component({
  templateUrl: './usuarios.html',
  styleUrl: './usuarios.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Usuarios {
  private readonly http = inject(HttpClient);
  private readonly sesion = inject(Sesion);
  private readonly router = inject(Router);
  private readonly destroy = inject(DestroyRef);
  private readonly ruta = '/api/usuarios';

  protected readonly cuentas = signal<CuentaResumen[]>([]);
  protected readonly cargando = signal(false);
  protected readonly guardando = signal<string | null>(null);
  protected readonly errorListado = signal('');
  protected readonly errorCambio = signal('');
  protected readonly confirmacion = signal('');
  protected readonly rolesEditables = rolesEditables;
  protected readonly nombres = nombreRol;

  constructor() {
    this.cargar();
  }

  protected cargar(): void {
    if (this.cargando()) return;
    this.cargando.set(true);
    this.errorListado.set('');
    this.http.get<CuentaResumen[]>(this.ruta)
      .pipe(takeUntilDestroyed(this.destroy), finalize(() => this.cargando.set(false)))
      .subscribe({
        next: (cuentas) => this.cuentas.set(cuentas),
        error: () => this.errorListado.set('No se pudo cargar la lista de usuarios.'),
      });
  }

  protected cambiar(cuenta: CuentaResumen, rol: RolEditable): void {
    if (this.guardando()) return;
    const asignado = !cuenta.roles.includes(rol);
    this.confirmacion.set('');
    this.errorCambio.set('');
    this.guardando.set(cuenta.id);

    this.http.put<CuentaResumen>(`${this.ruta}/${cuenta.id}/roles/${rol}`, { asignado })
      .pipe(takeUntilDestroyed(this.destroy), finalize(() => this.guardando.set(null)))
      .subscribe({
        next: (actualizada) => {
          if (actualizada.correo === this.sesion.perfil()?.correo) {
            this.sesion.olvidar();
            void this.router.navigate(['/entrar'], {
              queryParams: { volver: '/usuarios' },
              replaceUrl: true,
            });
            return;
          }
          this.cuentas.update((cuentas) =>
            cuentas.map((item) => item.id === actualizada.id ? actualizada : item),
          );
          this.confirmacion.set(
            `Rol ${this.nombres[rol]} ${asignado ? 'agregado a' : 'quitado de'} ${actualizada.usuario}.`,
          );
        },
        error: (error: unknown) => this.errorCambio.set(
          error instanceof HttpErrorResponse && error.status === 403
            ? 'Tu cuenta no tiene permiso para cambiar este rol.'
            : 'No se pudo guardar el cambio. Inténtalo de nuevo.',
        ),
      });
  }
}
