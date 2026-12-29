import { HttpClient, HttpErrorResponse, HttpParams } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { catchError, of, switchMap, tap, throwError } from 'rxjs';

export type Rol = 'TRABAJADOR' | 'COORDINADOR' | 'RESPONSABLE' | 'ADMINISTRADOR';

export const nombreRol: Record<Rol, string> = {
  TRABAJADOR: 'Trabajador',
  COORDINADOR: 'Coordinador',
  RESPONSABLE: 'Responsable',
  ADMINISTRADOR: 'Administrador',
};

export interface Perfil {
  usuario: string;
  correo: string;
  nombre: string;
  roles: Rol[];
}

export interface Disponibilidad {
  disponible: boolean;
  solicitudesActivas: number;
  limite: number;
  ocupada: boolean;
}

@Injectable({ providedIn: 'root' })
export class Sesion {
  private readonly http = inject(HttpClient);
  private readonly cuenta = signal<Perfil | null>(null);
  private readonly ruta = '/api/sesion';
  readonly perfil = this.cuenta.asReadonly();

  consultar() {
    return this.http.get<Perfil>(this.ruta + '/perfil').pipe(
      tap((perfil) => this.cuenta.set(perfil)),
      catchError((error: unknown) => {
        if (error instanceof HttpErrorResponse && error.status === 401) {
          this.olvidar();
          return of(null);
        }
        return throwError(() => error);
      }),
    );
  }

  entrar(usuario: string, password: string) {
    const datos = new HttpParams().set('username', usuario).set('password', password);
    return this.http.get<void>(this.ruta + '/csrf').pipe(
      switchMap(() => this.http.post<void>(this.ruta + '/entrar', datos)),
      switchMap(() => this.consultar()),
    );
  }

  salir() {
    return this.http.get<void>(this.ruta + '/csrf').pipe(
      switchMap(() => this.http.post<void>(this.ruta + '/salir', null)),
      tap(() => this.olvidar()),
    );
  }

  disponibilidad() {
    return this.http.get<Disponibilidad>(this.ruta + '/perfil/disponibilidad');
  }

  cambiarDisponibilidad(disponible: boolean) {
    return this.http.patch<Disponibilidad>(this.ruta + '/perfil/disponibilidad', { disponible });
  }

  olvidar(): void {
    this.cuenta.set(null);
  }
}
