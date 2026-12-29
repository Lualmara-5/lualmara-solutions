import { ChangeDetectionStrategy, Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { Formulario } from './formulario';
import { DatosSolicitud, ProblemaSolicitud, SolicitudesApi, leerProblema } from './solicitudes-api';

@Component({
  selector: 'app-nueva',
  imports: [Formulario, RouterLink],
  templateUrl: './nueva.html',
  styleUrl: './nueva.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Nueva {
  private readonly api = inject(SolicitudesApi);
  private readonly router = inject(Router);
  private readonly ruta = inject(ActivatedRoute);
  private readonly destroy = inject(DestroyRef);

  protected readonly ocupado = signal(false);
  protected readonly problema = signal<ProblemaSolicitud | null>(null);

  protected crear(datos: DatosSolicitud): void {
    if (this.ocupado()) return;
    this.problema.set(null);
    this.ocupado.set(true);

    this.api
      .crear(datos)
      .pipe(
        takeUntilDestroyed(this.destroy),
        finalize(() => this.ocupado.set(false)),
      )
      .subscribe({
        next: (creada) => void this.router.navigate(['/solicitudes', creada.id], { queryParamsHandling: 'preserve' }),
        error: (error: unknown) =>
          this.problema.set(leerProblema(error, 'No se pudo crear la solicitud.')),
      });
  }

  protected volver(): void {
    void this.router.navigate(['..'], { relativeTo: this.ruta, queryParamsHandling: 'preserve' });
  }
}
