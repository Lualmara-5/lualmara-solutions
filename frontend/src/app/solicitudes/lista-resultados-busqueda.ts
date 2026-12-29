import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ResultadoBusquedaSolicitud, nombreEstado, nombrePrioridad } from './solicitudes-api';

@Component({
  selector: 'app-lista-resultados-busqueda',
  imports: [RouterLink],
  templateUrl: './lista-resultados-busqueda.html',
  styleUrl: './lista-resultados-busqueda.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ListaResultadosBusqueda {
  readonly resultados = input.required<ResultadoBusquedaSolicitud[]>();
  readonly consulta = input.required<string>();
  readonly pagina = input(0);
  readonly abierto = output<void>();
  protected readonly estados = nombreEstado;
  protected readonly prioridades = nombrePrioridad;
}
