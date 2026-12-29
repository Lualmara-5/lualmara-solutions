# Lualmara Solutions

**Aplicación web full stack para gestionar solicitudes internas de principio a fin.**

Las personas pueden reportar un problema, adjuntar evidencia y saber quién lo está atendiendo. Coordinación asigna los casos según la especialidad y la carga del equipo. Cuando el responsable registra una solución, quien hizo la solicitud puede confirmarla o reabrir el caso.

[Probar la demo](#probar-la-demo) · [Guía de desarrollo local](docs/desarrollo-local.md) · [Contrato de la API](backend/src/main/resources/static/openapi.yaml)

## Cómo funciona

```mermaid
flowchart LR
    Pendiente --> Asignada --> EnProceso["En proceso"] --> Resuelta
    Resuelta -->|Confirma la solución| Cerrada
    Resuelta -->|El problema continúa| Reabierta
    Reabierta --> EnProceso
```

| Rol | Qué puede hacer |
| --- | --- |
| Solicitante | Crear y seguir sus solicitudes, adjuntar evidencia y responder a la solución. |
| Responsable | Atender los casos asignados, responder comentarios, registrar soluciones y solicitar una reasignación o un ajuste temporal de cupos. |
| Coordinación | Revisar prioridades, asignar casos y consultar la carga del equipo y los tiempos de atención. |
| Administración | Gestionar los roles habilitados para las cuentas. |

## Decisiones de ingeniería

- **Asignación por especialidad y capacidad.** El backend filtra a los responsables disponibles con cupo, sugiere a quien tiene menos solicitudes activas y vuelve a comprobar el cupo al confirmar la asignación.
- **Permisos aplicados en la API.** El acceso depende del rol y de la relación de la cuenta con cada solicitud. Las mismas reglas se aplican al abrir un caso por ID, buscarlo o acceder a sus adjuntos.
- **Trazabilidad y seguimiento.** El historial registra autor, fecha y motivo de los cambios cuando corresponde. Incluye asignaciones, prioridades, transiciones de estado y actividad sobre adjuntos. Las notificaciones y los recordatorios ayudan a dar seguimiento a las soluciones pendientes de confirmación.
- **Indicadores conectados a la operación.** El dashboard muestra las solicitudes creadas, resueltas y cerradas en el período elegido. Desde cada indicador se puede abrir la bandeja con el filtro correspondiente. La carga actual y la disponibilidad del equipo se consultan por separado.

## Stack y arquitectura

| Capa | Implementación |
| --- | --- |
| Frontend | Angular 22 y TypeScript. Interfaz adaptable a escritorio y móvil, organizada por funcionalidad. |
| Backend | Java 25 y Spring Boot. API REST, control de acceso con Spring Security y reglas de negocio en servicios transaccionales. |
| Persistencia | PostgreSQL, Spring Data JPA y JDBC. Migraciones versionadas con Flyway. |
| Pruebas | Vitest en el frontend. JUnit y pruebas de integración con PostgreSQL en el backend, incluidos permisos, cambios de estado y notificaciones. |

Explora el [frontend](frontend/) y el [backend](backend/).

## Probar la demo

En Windows, con PowerShell 7, JDK 25, Node.js 24 con npm y PostgreSQL instalados, ejecuta desde la raíz del repositorio:

```powershell
.\scripts\demo.ps1
```

Cuando la terminal muestre **Demo lista**, abre el [inicio de sesión local](http://127.0.0.1:4210/entrar). El script prepara una base de demo con solicitudes, adjuntos y cuentas ficticias. La [guía de desarrollo local](docs/desarrollo-local.md) incluye las credenciales y los comandos de prueba.

Para recorrer el flujo, abre **Demo · Certificado por asignar** como coordinador, revisa **Demo · Certificado con evidencias** como responsable y entra como solicitante para confirmar o reabrir una solicitud resuelta.
