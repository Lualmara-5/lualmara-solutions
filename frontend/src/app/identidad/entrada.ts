import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { finalize } from 'rxjs';
import { Sesion } from './sesion';
import { rutaInicial } from './acceso';

@Component({
  imports: [FormsModule],
  templateUrl: './entrada.html',
  styleUrl: './identidad.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Entrada {
  private readonly sesion = inject(Sesion);
  private readonly ruta = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroy = inject(DestroyRef);

  protected usuario = '';
  protected clave = '';
  protected readonly ocupado = signal(false);
  protected readonly problema = signal(
    this.ruta.snapshot.queryParamMap.has('conexion') ? 'No pudimos conectar con el servicio.' : '',
  );

  protected entrar(): void {
    if (this.ocupado()) return;
    this.problema.set('');
    this.ocupado.set(true);

    this.sesion.entrar(this.usuario.trim(), this.clave)
      .pipe(takeUntilDestroyed(this.destroy), finalize(() => this.ocupado.set(false)))
      .subscribe({
        next: (perfil) => {
          this.clave = '';
          if (!perfil) {
            this.problema.set('No pudimos abrir la sesión. Inténtalo de nuevo.');
            return;
          }
          const destino = this.ruta.snapshot.queryParamMap.get('volver');
          const interno = destino && /^(\/(?:solicitudes|asignaciones)(?:\/[^?]*)?|\/perfil|\/usuarios|\/dashboard)(?:\?.*)?$/.test(destino);
          void this.router.navigateByUrl(interno && destino !== '/solicitudes' ? destino : rutaInicial(perfil), {
            replaceUrl: true,
          });
        },
        error: (error: unknown) => {
          this.clave = '';
          this.problema.set(
            error instanceof HttpErrorResponse && error.status === 401
              ? 'Usuario o contraseña incorrectos.'
              : 'No pudimos iniciar sesión. Inténtalo de nuevo.',
          );
        },
      });
  }
}
