import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, computed, inject, input, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { CategoriaSolicitud, DatosSolicitud, ProblemaSolicitud, Solicitud, SolicitudesApi } from './solicitudes-api';

function contieneTexto(control: AbstractControl<string>): ValidationErrors | null {
  return control.value.trim() ? null : { obligatorio: true };
}

@Component({
  selector: 'app-formulario-solicitud',
  imports: [ReactiveFormsModule],
  templateUrl: './formulario.html',
  styleUrl: './formulario.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Formulario implements OnInit {
  readonly inicial = input<Solicitud>();
  readonly ocupado = input(false);
  readonly problema = input<ProblemaSolicitud | null>(null);
  readonly guardar = output<DatosSolicitud>();
  readonly cancelar = output<void>();

  private readonly api = inject(SolicitudesApi);
  private readonly destroy = inject(DestroyRef);
  protected readonly permiteCategoria = computed(() => (this.inicial()?.estado ?? 'PENDIENTE') === 'PENDIENTE');
  protected readonly categorias = signal<CategoriaSolicitud[] | null>(null);
  protected readonly falloCategorias = signal(false);

  protected readonly maxTitulo = 150;
  protected readonly maxDescripcion = 4000;
  protected readonly formulario = inject(FormBuilder).nonNullable.group({
    titulo: ['', [contieneTexto, Validators.maxLength(this.maxTitulo)]],
    descripcion: ['', [contieneTexto, Validators.maxLength(this.maxDescripcion)]],
    categoria: [''],
  });

  ngOnInit(): void {
    const datos = this.inicial();
    if (datos) {
      this.formulario.setValue({
        titulo: datos.titulo,
        descripcion: datos.descripcion,
        categoria: datos.categoria?.codigo ?? '',
      });
    } else {
      this.formulario.controls.categoria.setValidators(Validators.required);
      this.formulario.controls.categoria.updateValueAndValidity();
    }
    if (this.permiteCategoria()) this.cargarCategorias();
  }

  protected cargarCategorias(): void {
    this.falloCategorias.set(false);
    this.api.categorias().pipe(takeUntilDestroyed(this.destroy)).subscribe({
      next: (categorias) => this.categorias.set(categorias),
      error: () => this.falloCategorias.set(true),
    });
  }

  protected error(campo: keyof DatosSolicitud): string | undefined {
    const control = this.formulario.controls[campo];
    if (control.touched && control.hasError('required')) return 'Selecciona una categoría.';
    if (control.touched && control.hasError('obligatorio')) {
      return campo === 'titulo' ? 'Escribe un título.' : 'Escribe una descripción.';
    }
    if (control.touched && control.hasError('maxlength')) {
      const max = campo === 'titulo' ? this.maxTitulo : this.maxDescripcion;
      return 'Este campo admite hasta ' + max + ' caracteres.';
    }
    return this.problema()?.campos[campo];
  }

  protected enviar(): void {
    if (this.ocupado()) return;
    this.formulario.markAllAsTouched();
    if (this.formulario.valid) this.guardar.emit(this.formulario.getRawValue());
  }
}
