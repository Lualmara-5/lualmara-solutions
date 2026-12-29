# Lualmara Solutions

Aplicación web para gestionar solicitudes internas de empleados, desde el registro y la asignación hasta la confirmación de la solución.

## Por qué existe

Cuando una solicitud se atiende entre varias personas, es fácil perder de vista quién la tiene a cargo, qué falta por hacer o si la solución realmente le sirvió al solicitante. Lualmara Solutions nació para darle a cada caso un responsable, un estado visible y un historial que permita reconstruir cómo se tomó cada decisión.

El contexto funcional de **Talento B** orientó el proyecto hacia un problema de operación interna. La idea fue llevar un flujo de trabajo completo a una aplicación y resolver sus reglas de negocio en el código. Por ejemplo, Coordinación considera la especialidad y los cupos disponibles al asignar un caso, y el solicitante puede confirmar la solución o reabrirlo si el problema continúa.

## Qué hace

- **Solicitante.** Registra y consulta sus casos, adjunta evidencias y confirma o reabre la solicitud cuando recibe una solución.
- **Responsable.** Atiende los casos que tiene asignados, registra soluciones y puede solicitar una reasignación o una reducción temporal de cupos.
- **Coordinación.** Clasifica, prioriza, asigna y reasigna solicitudes. También consulta indicadores de carga y tiempos de atención.
- **Administración.** Gestiona los roles habilitados para cada cuenta. La visibilidad de las solicitudes depende del rol y de la relación con el caso.

El historial registra acciones como cambios de prioridad, asignaciones y retiros de archivos. El buscador, las notificaciones y los recordatorios de confirmación muestran las solicitudes que cada cuenta tiene permiso para consultar.

## Tecnología y decisiones de diseño

| Parte | Tecnología y propósito |
| --- | --- |
| Interfaz | Angular 22 y TypeScript. Formularios, bandejas por rol y navegación adaptable a móvil. |
| API | Java 25 y Spring Boot. Spring MVC expone la API REST y Spring Security aplica los permisos del servidor. |
| Datos | PostgreSQL con Spring Data JPA y JDBC. Flyway versiona los cambios del esquema. |
| Construcción y pruebas | Gradle Wrapper con Kotlin DSL y JUnit para el backend. npm, Angular CLI y Vitest para el frontend. |
| Contrato | OpenAPI describe los recursos, permisos y respuestas de la API. |

El backend está organizado por capas. Los **controladores** reciben las peticiones HTTP, los **servicios** ejecutan reglas como asignar un responsable o reabrir una solicitud, y los **repositorios** acceden a los datos. Las pruebas con PostgreSQL cubren permisos, transiciones de estado, paginación y notificaciones. El frontend se organiza por funcionalidad, en áreas de identidad, solicitudes, coordinación y notificaciones.

## Explorar el repositorio

- [Guía de desarrollo local](docs/desarrollo-local.md) para configurar PostgreSQL, iniciar la aplicación y ejecutar las pruebas.
- [Frontend](frontend/) y [backend](backend/).
- [Contrato OpenAPI](backend/src/main/resources/static/openapi.yaml) y [roadmap](ROADMAP.md).
