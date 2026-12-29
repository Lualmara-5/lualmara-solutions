import { Routes } from '@angular/router';
import { redirigirInicio, requiereSesion } from './identidad/acceso';

const listado = () => import('./solicitudes/listado').then((m) => m.Listado);

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: redirigirInicio },
  {
    path: 'entrar',
    title: 'Iniciar sesión · Lualmara Solutions',
    loadComponent: () => import('./identidad/entrada').then((m) => m.Entrada),
  },
  {
    path: 'dashboard',
    title: 'Dashboard de coordinación · Lualmara Solutions',
    data: { rol: 'COORDINADOR' },
    canActivate: [requiereSesion],
    loadComponent: () => import('./coordinacion/dashboard').then((m) => m.Dashboard),
  },
  {
    path: 'buscar',
    title: 'Resultados de búsqueda · Lualmara Solutions',
    canActivate: [requiereSesion],
    loadComponent: () => import('./solicitudes/pagina-busqueda').then((m) => m.PaginaBusqueda),
  },
  {
    path: 'notificaciones',
    title: 'Notificaciones · Lualmara Solutions',
    canActivate: [requiereSesion],
    loadComponent: () => import('./notificaciones/bandeja-notificaciones').then((m) => m.BandejaNotificaciones),
  },
  {
    path: 'perfil',
    title: 'Mi perfil · Lualmara Solutions',
    canActivate: [requiereSesion],
    loadComponent: () => import('./identidad/mi-perfil').then((m) => m.MiPerfil),
  },
  {
    path: 'usuarios',
    title: 'Usuarios · Lualmara Solutions',
    canActivate: [requiereSesion],
    data: { rol: 'ADMINISTRADOR' },
    loadComponent: () => import('./identidad/usuarios').then((m) => m.Usuarios),
  },
  { path: 'asignaciones/:id', pathMatch: 'full', redirectTo: '/solicitudes/:id?ambito=TODAS' },
  { path: 'asignaciones', pathMatch: 'full', redirectTo: '/solicitudes/todas?estado=PENDIENTE' },
  {
    path: 'solicitudes',
    children: [
      {
        path: '',
        pathMatch: 'full',
        title: 'Mis solicitudes · Lualmara Solutions',
        loadComponent: listado,
        canActivate: [requiereSesion],
        data: { rol: 'TRABAJADOR', ambito: 'PROPIAS', titulo: 'Mis solicitudes' },
      },
      {
        path: 'todas',
        title: 'Todas las solicitudes · Lualmara Solutions',
        loadComponent: listado,
        canActivate: [requiereSesion],
        data: { rol: 'COORDINADOR', ambito: 'TODAS', titulo: 'Todas las solicitudes' },
      },
      {
        path: 'asignadas',
        title: 'Solicitudes asignadas · Lualmara Solutions',
        loadComponent: listado,
        canActivate: [requiereSesion],
        data: { rol: 'RESPONSABLE', ambito: 'ASIGNADAS', titulo: 'Solicitudes asignadas' },
      },
      {
        path: 'nueva',
        title: 'Nueva solicitud · Lualmara Solutions',
        canActivate: [requiereSesion],
        data: { rol: 'TRABAJADOR' },
        loadComponent: () => import('./solicitudes/nueva').then((m) => m.Nueva),
      },
      {
        path: ':id',
        title: 'Detalle de solicitud · Lualmara Solutions',
        canActivate: [requiereSesion],
        loadComponent: () => import('./solicitudes/detalle').then((m) => m.Detalle),
      },
    ],
  },
  { path: '**', redirectTo: '/' },
];
