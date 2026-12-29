# Roadmap de Lualmara Solutions

Lualmara Solutions será una aplicación interna para registrar, asignar, atender y cerrar solicitudes de trabajadores. El contexto funcional de Talento B amplía el proyecto con identidad, permisos, asignaciones y trazabilidad.

El proyecto ya cuenta con una API Spring Boot, PostgreSQL administrado con Flyway y tres pantallas Angular conectadas. El formulario, el listado, el detalle, el contrato OpenAPI y las pruebas son la base de las siguientes entregas.

## V1 · Flujo completo de una solicitud

### Fase 1 · Identidad, acceso y perfil

- TI crea las cuentas con correo corporativo y asigna el rol `ADMINISTRADOR`. El inicio de sesión usa el usuario corto.
- Modelar una cuenta con `TRABAJADOR` como rol base y los roles adicionales `COORDINADOR`, `RESPONSABLE` y `ADMINISTRADOR`.
- Agregar **Usuarios** para que administración consulte todas las cuentas y gestione `COORDINADOR` y `RESPONSABLE` con aprobación del área. Registrar el autor y la fecha de cada cambio.
- Implementar inicio y cierre de sesión, consulta del usuario autenticado y pantalla **Mi perfil**.
- Definir y probar la autorización en dos niveles, por rol y por relación con la solicitud. El backend identifica al usuario que realiza cada acción.
- Crear la estructura de navegación Angular con barra lateral, barra superior y accesos visibles según los roles de la cuenta.
- Preparar cuentas de prueba, incluida una persona que sea trabajadora y responsable a la vez.

**Criterio de cierre** · Una misma cuenta puede acceder a las opciones de sus dos roles. Las rutas y operaciones protegidas se verifican también desde la API.

### Fase 2 · Propiedad, categorías y vistas de solicitudes

- Añadir el catálogo con Flyway. Las solicitudes anteriores conservan su propietario y muestran **Sin categoría**. Las filas sin propietario quedan visibles para coordinación.
- Cargar categorías de tecnología, personal, documentos, vacaciones, nómina e instalaciones, incluida **Otros / No lo sé**.
- Requerir la categoría al crear y permitir que el solicitante la cambie mientras la solicitud siga pendiente.
- Incorporar la categoría al detalle y a las tres bandejas protegidas en Fase 1. **Mis solicitudes** muestra las propias, **Todas las solicitudes** corresponde al coordinador y **Solicitudes asignadas** muestra las que atiende el responsable.
- Combinar filtros de categoría y estado en las tres bandejas. Probar paginación y acceso con cuentas distintas, incluida la consulta directa por ID.

**Criterio de cierre** · El trabajador puede crear y consultar sus solicitudes, y un compañero con el mismo rol carece de acceso a ellas.

### Fase 3 · Revisión y primera asignación

- Revisar las solicitudes pendientes y asignarlas desde el detalle en **Todas las solicitudes**. Mostrar los responsables de la categoría con su carga activa y recomendar a quien tenga menos.
- Implementar el paso `PENDIENTE → ASIGNADA` y mostrar quién atiende la solicitud en el detalle.
- Impedir en el backend que una persona sea asignada a una solicitud propia. Si no hay un responsable elegible, la solicitud sigue pendiente.
- Guardar la categoría revisada, la asignación y el historial en una misma transacción, con autor y fecha.

**Criterio de cierre** · El coordinador asigna la solicitud, el responsable la encuentra en su bandeja y el solicitante ve quién la atiende.

### Fase 4 · Atención, comentarios y resolución

- Adaptar el detalle para que el responsable asignado pueda iniciar la atención y pasar de `ASIGNADA` a `EN_PROCESO`.
- Crear comentarios como registros independientes con autor, fecha y mensaje. Incorporar la conversación cronológica y permitir que el responsable pida aclaraciones y el solicitante responda.
- Mostrar en el mismo detalle los comentarios, las asignaciones y los cambios de estado, con un orden estable.
- Exigir una solución registrada antes de pasar de `EN_PROCESO` a `RESUELTA`. La vista del solicitante mostrará **Resuelta · Esperando confirmación**.
- Probar concurrencia, intentos de actuar sobre solicitudes ajenas y conservación del historial ante un rechazo.

**Criterio de cierre** · La atención y la solución quedan registradas y el trabajador puede seguirlas desde su detalle.

### Fase 5 · Confirmación, reapertura y dashboard

- Permitir al solicitante confirmar la solución para pasar de `RESUELTA` a `CERRADA` o indicar que el problema continúa para pasar a `REABIERTA`.
- Registrar la decisión y el motivo de la reapertura. Definir el destino de la solicitud reabierta antes de habilitar de nuevo su atención.
- Mantener en espera de confirmación las solicitudes sin respuesta hasta que se apruebe una regla de seguimiento.
- Completar un **Dashboard** compartido con secciones según los roles y enlaces a las bandejas correspondientes.
- Comprobar el recorrido completo con tres usuarios. Incluir cierre, reapertura y una cuenta que reporta un problema propio mientras atiende solicitudes ajenas.
- Actualizar OpenAPI, preparar datos ficticios para la demo y verificar la compilación y las pruebas de ambos proyectos.

**Criterio de cierre de V1** · Una solicitud pasa por creación, asignación, atención, resolución y confirmación. Cada participante ve solo las acciones y datos autorizados, y el historial permite seguir el recorrido.

```mermaid
flowchart LR
    Pendiente --> Asignada --> EnProceso[En proceso] --> Resuelta
    Resuelta -->|Confirma la solución| Cerrada
    Resuelta -->|El problema continúa| Reabierta
```

## V2 · Operación del coordinador

### Fase 6 · Disponibilidad, carga y reasignaciones

- Añadir disponibilidad al perfil del responsable y excluir de nuevas asignaciones a quienes estén indisponibles.
- Incorporar la disponibilidad al cálculo de candidatos del detalle y mantener la selección en manos del coordinador.
- Permitir solicitar una reasignación cuando el responsable no puede resolver el problema y conservar cada cambio de responsable en el historial.
- Definir cómo representar áreas múltiples y cuándo una solicitud requiere colaboración de más de un responsable.

### Fase 7 · Búsqueda, supervisión y casos especiales

- Ampliar la búsqueda y los filtros por categoría, estado, fechas y responsable.
- Añadir indicadores de volumen, carga y tiempos a la vista del coordinador, con fechas y estados que permitan reproducir cada cálculo.
- Incorporar la gestión de duplicados y el estado `CANCELADA` cuando estén aprobadas la autoridad y la justificación para cancelar.
- Probar sugerencias con disponibilidad y carga distintas, reasignaciones con historial y consultas estadísticas con datos conocidos.

**Criterio de cierre de V2** · El coordinador puede priorizar su trabajo, reasignar y revisar la carga y los tiempos con datos verificables.

## V3 · Mejoras de seguimiento

### Fase 8 · Prioridades, adjuntos y notificaciones

- Incorporar las prioridades aprobadas, con reglas claras para asignarlas y modificarlas.
- Añadir adjuntos con los tipos, límites y permisos que se acuerden.
- Añadir notificaciones y conectar el buscador de la barra superior con los resultados autorizados.
- Implementar recordatorios o cierre automático si se aprueba una regla para solicitudes resueltas sin confirmación.
- Completar la verificación de accesibilidad, diseño móvil y entrega reproducible. Mantener una demo con información ficticia.

## Pantallas y componentes compartidos

| Entrega | Pantallas |
| --- | --- |
| Identidad | Inicio de sesión, Mi perfil y Usuarios |
| Propiedad y categorías | Mis solicitudes, Crear solicitud, Detalle de solicitud, Todas las solicitudes y Solicitudes asignadas |
| Asignación | Detalle de solicitud |
| Atención | Detalle de atención, construido sobre el componente de detalle |
| Confirmación | Dashboard adaptado a los roles |

La dirección visual usa navegación azul marino, fondos claros, acento azul y etiquetas de estado en tonos suaves. La barra lateral y la barra superior se adaptan a móvil. Las confirmaciones se reservan para acciones importantes, como cerrar o reabrir una solicitud.

## Decisiones según el bloque que habilitan

| Antes de | Decisiones |
| --- | --- |
| Identidad y permisos | TI da de alta las cuentas y concede `ADMINISTRADOR`. Administración gestiona `COORDINADOR` y `RESPONSABLE` con aprobación del área. |
| Propiedad y categorías | Qué hacer con solicitudes existentes sin un solicitante registrado. |
| Asignación y atención | Qué puede modificar el coordinador después de asignar. Quién ve los comentarios y si habrá notas internas. |
| Reapertura y reasignación | A quién vuelve una solicitud reabierta. Si el responsable puede rechazar una asignación o solicitar reasignación. Cómo se representan las áreas múltiples y la colaboración entre responsables. |
| Duplicados y cancelación | Quién puede cancelar, en qué situaciones y con qué justificación. |
| Seguimiento | Cuándo recordar o cerrar por falta de confirmación, qué prioridades y adjuntos se admiten y qué eventos generan notificaciones. |

Cada fase entrega cambios en backend y frontend cuando el recorrido lo requiera. El cierre incluye pruebas de reglas, permisos y persistencia, además de una comprobación de navegador para los flujos principales.
