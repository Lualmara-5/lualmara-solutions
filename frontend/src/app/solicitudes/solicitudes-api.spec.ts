import { HttpErrorResponse, provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Solicitud, SolicitudesApi, leerProblema } from './solicitudes-api';

describe('SolicitudesApi', () => {
  const solicitud: Solicitud = {
    puedeEditar: true,
    puedeCambiarEstado: false,
    puedeComentar: false,
    esSolicitante: true,
    revisionResolucion: 0,
    reasignacionPendienteId: null,
    puedePedirReasignacion: false,
    prioridad: 'NORMAL',
    reduccionCapacidad: null,
    id: 45,
    titulo: 'Acceso al portal',
    descripcion: 'La página muestra un error.',
    categoria: { codigo: 'ACCESO_CUENTAS', nombre: 'Acceso y cuentas' },
    responsable: null,
    estado: 'PENDIENTE',
    fechaCreacion: '2026-12-24T18:00:00Z',
  };

  let api: SolicitudesApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    api = TestBed.inject(SolicitudesApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('envía la página, el tamaño y el filtro al backend', () => {
    api.listar(1, 8, 'EN_PROCESO', 'ASIGNADAS', 'VACACIONES_PERMISOS')
      .subscribe((pagina) => expect(pagina.totalElementos).toBe(9));

    const consulta = http.expectOne(
      '/api/solicitudes?pagina=1&tamano=8&ambito=ASIGNADAS&estado=EN_PROCESO&categoria=VACACIONES_PERMISOS',
    );
    expect(consulta.request.method).toBe('GET');
    consulta.flush({ contenido: [], pagina: 1, tamano: 8, totalElementos: 9, totalPaginas: 2 });
  });

  it('omite el filtro cuando se seleccionan todos los estados', () => {
    api.listar(0, 8, '').subscribe();
    http.expectOne('/api/solicitudes?pagina=0&tamano=8').flush({
      contenido: [],
      pagina: 0,
      tamano: 8,
      totalElementos: 0,
      totalPaginas: 0,
    });
  });

  it('envía juntos los filtros de coordinación y obtiene el resumen por separado', () => {
    api.listar(0, 8, 'PENDIENTE', 'TODAS', 'SIN_CATEGORIA', {
      q: '#45', responsable: 'SIN_RESPONSABLE', creadaDesde: '2026-12-01',
      creadaHasta: '2026-12-02', reasignacionPendiente: true, antiguasPrimero: true,
    }).subscribe();
    const consulta = http.expectOne((req) => req.url === '/api/solicitudes');
    for (const [campo, valor] of Object.entries({
      q: '#45', responsable: 'SIN_RESPONSABLE', creadaDesde: '2026-12-01', creadaHasta: '2026-12-02',
      reasignacionPendiente: 'true', antiguasPrimero: 'true', estado: 'PENDIENTE', categoria: 'SIN_CATEGORIA',
    })) {
      expect(consulta.request.params.get(campo)).toBe(valor);
    }
    consulta.flush({ contenido: [], pagina: 0, tamano: 8, totalElementos: 0, totalPaginas: 0 });

    api.bandejaCoordinacion().subscribe((resumen) => expect(resumen.pendientes.porAsignar).toBe(4));
    http.expectOne('/api/solicitudes/bandeja-coordinacion').flush({
      pendientes: { porAsignar: 4, reasignaciones: 0, porConfirmar: 2 }, responsables: [],
    });
  });

  it('crea una solicitud usando el cuerpo del formulario', () => {
    const datos = { titulo: solicitud.titulo, descripcion: solicitud.descripcion, categoria: 'ACCESO_CUENTAS' };
    api.crear(datos).subscribe((respuesta) => expect(respuesta.id).toBe(solicitud.id));

    const peticion = http.expectOne('/api/solicitudes');
    expect(peticion.request.method).toBe('POST');
    expect(peticion.request.body).toEqual(datos);
    peticion.flush(solicitud, { status: 201, statusText: 'Created' });
  });

  it('consulta y edita la solicitud por su ID', () => {
    api.consultar('45').subscribe((respuesta) => expect(respuesta).toEqual(solicitud));
    const consulta = http.expectOne('/api/solicitudes/45');
    expect(consulta.request.method).toBe('GET');
    consulta.flush(solicitud);

    api.editar('45', { titulo: 'Título editado' }).subscribe();
    const edicion = http.expectOne('/api/solicitudes/45');
    expect(edicion.request.method).toBe('PATCH');
    expect(edicion.request.body).toEqual({ titulo: 'Título editado' });
    edicion.flush({ ...solicitud, titulo: 'Título editado' });
  });

  it('solicita la transición al endpoint de estado', () => {
    api.cambiarEstado('45', 'EN_PROCESO').subscribe();
    const peticion = http.expectOne('/api/solicitudes/45/estado');
    expect(peticion.request.method).toBe('PATCH');
    expect(peticion.request.body).toEqual({ estado: 'EN_PROCESO' });
    peticion.flush({ ...solicitud, estado: 'EN_PROCESO' });
  });

  it('extrae el detalle y los mensajes de validación del backend', () => {
    const fallo = new HttpErrorResponse({
      status: 400,
      error: {
        detail: 'Revisa los campos.',
        errores: [{ campo: 'titulo', mensaje: 'Es obligatorio.' }],
      },
    });

    expect(leerProblema(fallo, 'Error')).toEqual({
      detalle: 'Revisa los campos.',
      campos: { titulo: 'Es obligatorio.' },
    });
  });
});
