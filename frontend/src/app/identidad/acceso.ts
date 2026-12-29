import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { CanActivateFn, RedirectFunction, Router } from '@angular/router';
import { catchError, map, of, throwError } from 'rxjs';
import { Perfil, Rol, Sesion } from './sesion';

export function rutaInicial(perfil: Perfil): string {
  return perfil.roles.includes('COORDINADOR') ? '/solicitudes/todas' : '/solicitudes';
}

export const redirigirInicio: RedirectFunction = () => {
  const sesion = inject(Sesion);
  const router = inject(Router);
  return sesion.consultar().pipe(
    map((perfil) => router.parseUrl(perfil ? rutaInicial(perfil) : '/entrar')),
    catchError(() => of(router.createUrlTree(['/entrar'], { queryParams: { conexion: 'error' } }))),
  );
};

export const requiereSesion: CanActivateFn = (ruta, estado) => {
  const sesion = inject(Sesion);
  const router = inject(Router);
  const rol = ruta.data['rol'] as Rol | undefined;

  return sesion.consultar().pipe(
    map((perfil) => {
      if (!perfil) return router.createUrlTree(['/entrar'], { queryParams: { volver: estado.url } });
      return !rol || perfil.roles.includes(rol) || router.createUrlTree(['/perfil']);
    }),
    catchError(() =>
      of(router.createUrlTree(['/entrar'], { queryParams: { conexion: 'error', volver: estado.url } })),
    ),
  );
};

export const vigilarSesion: HttpInterceptorFn = (peticion, siguiente) => {
  const sesion = inject(Sesion);
  const router = inject(Router);
  return siguiente(peticion).pipe(
    catchError((error: unknown) => {
      if (
        error instanceof HttpErrorResponse &&
        error.status === 401 &&
        (peticion.url.startsWith('/api/solicitudes') || peticion.url.startsWith('/api/usuarios') ||
          peticion.url.startsWith('/api/coordinacion/') || peticion.url.startsWith('/api/notificaciones') ||
          peticion.url === '/api/categorias') &&
        sesion.perfil()
      ) {
        sesion.olvidar();
        void router.navigate(['/entrar'], { queryParams: { volver: router.url }, replaceUrl: true });
      }
      return throwError(() => error);
    }),
  );
};
