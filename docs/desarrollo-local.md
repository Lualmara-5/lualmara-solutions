# Guía de desarrollo local

## Demo reproducible de la Fase 8

En Windows, instala PowerShell 7, JDK 25, Node.js 24 con npm y los binarios de PostgreSQL. La primera ejecución puede necesitar conexión a internet para que Gradle y npm descarguen dependencias. Desde la raíz del repositorio, ejecuta

```powershell
.\scripts\demo.ps1
```

El script inicia un PostgreSQL local dedicado en el puerto `55429`, aplica Flyway a `lualmara_solutions_demo`, carga los ejemplos una sola vez y levanta el backend en `8089` y Angular en `4210`. Abre [la demo](http://127.0.0.1:4210/entrar) cuando aparezca **Demo lista**. Mantén abierta la terminal. Pulsa **Ctrl+C** para detener los servicios que inició el script.

Los datos y registros se guardan en `%LOCALAPPDATA%\LualmaraSolutions\demo-roles`. La demo anterior conserva sus datos en `%LOCALAPPDATA%\LualmaraSolutions\demo`. Volver a ejecutar el script conserva los cambios que hayas hecho en la demo. Para repetir el recorrido desde cero sin borrar esos datos, selecciona otro directorio vacío. Si PostgreSQL está en una ruta distinta, indica su carpeta `bin` con `-PostgresBin`.

```powershell
.\scripts\demo.ps1 -Estado "$env:LOCALAPPDATA\LualmaraSolutions\demo-nueva"
```

Las contraseñas de esta tabla son ficticias y pertenecen a la demo local.

| Usuario | Contraseña demo | Roles |
| --- | --- | --- |
| `luimartinezra` | `Demo-4AC8AB8ED7DFC64136BC71E89546` | Trabajador |
| `secadavid` | `Demo-7A48A8F94FE94EA03AB9E6851F65` | Trabajador y Coordinador |
| `dagarzon` | `Demo-DBCC4801059195635F15D9732077` | Trabajador y Responsable de apoyo en Documentos y certificados |

Cada cuenta de la siguiente tabla tiene los roles de Trabajador y Responsable.

| Categoría | Usuario | Contraseña demo |
| --- | --- | --- |
| Acceso y cuentas | `andresacosta` | `Demo-BA53478EEB4EF4FD799A` |
| Equipos y periféricos | `mateorios` | `Demo-78FD5F0B6C9790305211` |
| Software y aplicaciones | `valemolina` | `Demo-28808C875B757946FB31` |
| Red y conectividad | `nicomendez` | `Demo-3881ACFCC7A18F74D64B` |
| Recursos humanos | `lauragil` | `Demo-CF108BF5A99221F25B70` |
| Documentos y certificados | `pauburitica` | `Demo-E6293C6258F2490D619F` |
| Vacaciones y permisos | `isabelvega` | `Demo-984EBD7AA1D73B3ECF42` |
| Nómina y beneficios | `julianpardo` | `Demo-D1D2C5D2C836031EB4A3` |
| Instalaciones y servicios internos | `camirojas` | `Demo-8934F7AE0D527A5D0403` |
| Otros / No lo sé | `tomassuarez` | `Demo-8506E4EC46D817C28964` |

1. Entra como `luimartinezra` y abre la campana. **Demo · Confirmación con un recordatorio** tiene un aviso y **Demo · Confirmación con dos recordatorios** tiene dos. Abre un aviso para confirmar la solución o reabrir el caso.
2. Entra como `pauburitica` y abre **Demo · Certificado con evidencias**. Encontrarás un PDF, una imagen y el historial de prioridad, asignación y atención. Las demás cuentas especialistas también tienen casos en su bandeja.
3. Entra como `secadavid` y busca **Demo · Certificado por asignar** para cambiar su prioridad y asignarlo. Busca **Demo · Solicitud de otra cuenta** y repite la búsqueda como `luimartinezra` para comprobar el permiso.
4. Entra como `dagarzon` para pasar de **Mis solicitudes** a **Solicitudes asignadas** con la misma cuenta.

En **Dashboard → Carga actual del equipo**, la demo incluye estos ejemplos:

| Responsable | Casos activos / Cupo | Estado |
| --- | --- | --- |
| Paula Buriticá | 1 / 3 | Disponible |
| Andrés López | 3 / 3 | Cupo completo |
| Sofía Castro | 2 / 1 | Sobre el cupo, con una reducción temporal aprobada |
| Diego Vargas | 1 / 3 | Indisponible por elección, con dos cupos libres |

Al iniciar la demo, el script agrega los tres ejemplos nuevos una sola vez a la base existente. Puedes seguir usando tus solicitudes y cuentas de prueba.

## Identidad, acceso y perfil

Configura `CORPORATE_DOMAIN` en el backend. El valor predeterminado para desarrollo es `empresaficticia.com`. En el inicio de sesión, el usuario de `luimartinezra@empresaficticia.com` es `luimartinezra`. **Mi perfil** muestra el correo completo y los roles.

Inicia PostgreSQL y ejecuta `BackendApplication` desde IntelliJ con `DB_PASSWORD`. Para trabajar por HTTP en local, configura también `SESSION_COOKIE_SECURE=false`. En un despliegue deja la cookie segura habilitada y sirve la interfaz y `/api` en el mismo origen HTTPS.

### Altas y administración de roles

TI ejecuta estos comandos desde una terminal interactiva con acceso a la configuración y la base del backend. El comando de alta pide la contraseña inicial sin mostrarla ni recibirla como argumento. Configura `CORPORATE_DOMAIN` y las mismas variables de base de datos que usa la aplicación.

```powershell
Set-Location backend
.\gradlew.bat bootJar
$jar = 'build/libs/lualmara-solutions-0.0.1-SNAPSHOT.jar'
java -jar $jar cuentas crear luimartinezra@empresaficticia.com 'Luis Martínez'
java -jar $jar cuentas roles luimartinezra RESPONSABLE
```

Cada cuenta empieza con `TRABAJADOR`. Con aprobación del área, una persona con `ADMINISTRADOR` puede consultar las cuentas y agregar o quitar `COORDINADOR` y `RESPONSABLE` desde **Usuarios**. Para conceder `ADMINISTRADOR`, TI ejecuta `cuentas roles secadavid COORDINADOR ADMINISTRADOR` desde la terminal.

El comando sustituye los roles adicionales y conserva `TRABAJADOR`. Para revocar todos los adicionales, ejecuta `cuentas roles usuario`. Cada cambio registra quién lo hizo, el rol afectado y la fecha. Cuando cambian los roles, las sesiones previas de la cuenta dejan de ser válidas.

Para seguir los ejemplos manuales de esta guía, prepara estas cuentas en una base de desarrollo. Las pruebas de integración crean sus propias cuentas de prueba.

| Usuario corto | Roles |
| --- | --- |
| `luimartinezra` | TRABAJADOR |
| `dagarzon` | TRABAJADOR y RESPONSABLE |
| `pauburitica` | TRABAJADOR y RESPONSABLE de Documentos y certificados |
| `isabelvega` | TRABAJADOR y RESPONSABLE de Acceso y cuentas |
| `secadavid` | TRABAJADOR, COORDINADOR y ADMINISTRADOR |

Las solicitudes nuevas toman el solicitante de la sesión y requieren una categoría del catálogo. El solicitante puede cambiarla mientras la solicitud esté **Pendiente**. Las filas anteriores conservan su propietario y muestran **Sin categoría** cuando corresponda. Las filas sin propietario se consultan desde **Todas las solicitudes**. Cada bandeja permite combinar sus filtros de estado y categoría.

### Asignación por categoría

El coordinador entra a **Todas las solicitudes**. En el detalle de una solicitud pendiente, elige **Asignar** para revisar la categoría y seleccionar al responsable. La pantalla ordena los candidatos por cantidad de solicitudes activas y recomienda al primero. Una cuenta aparece **Libre** cuando su carga activa es cero. Al confirmar, se guardan la categoría revisada, el responsable y el estado **Asignada**. El historial registra el autor, la fecha y las categorías anterior y elegida.

TI define las categorías que atiende cada cuenta con rol `RESPONSABLE`. El comando admite uno o varios códigos de `GET /api/categorias` y sustituye la lista anterior.

```powershell
java -jar $jar cuentas roles pauburitica RESPONSABLE
java -jar $jar cuentas especialidades pauburitica DOCUMENTOS_CERTIFICADOS
```

### Atención y resolución

1. En **Mis solicitudes**, `luimartinezra` crea una solicitud de **Documentos y certificados**.
2. En **Todas las solicitudes**, `secadavid` abre el caso y lo asigna a `pauburitica`.
3. En **Solicitudes asignadas**, `pauburitica` abre el detalle y pulsa **Iniciar atención**. El caso queda **En proceso**.
4. En **Actividad**, Paula pide una aclaración y Luis responde desde su propio detalle. **Actualizar actividad** permite ver las novedades de la otra cuenta. Coordinación puede consultar el historial.
5. Paula pulsa **Marcar como resuelta**, describe qué hizo y elige **Guardar solución y resolver**. Luis ve la solución en **Actividad** y el estado **Resuelta · Esperando confirmación**.

Los comentarios se publican durante la atención. Cada comentario y cambio de estado guarda su autor y fecha. La resolución y su solución se registran en la misma transacción.

### Confirmación y reapertura

Para probar ambos caminos, configura la especialidad `ACCESO_CUENTAS` para `isabelvega`, crea dos solicitudes de **Acceso y cuentas** como `luimartinezra` y asígnalas a Isabel desde coordinación. Isabel inicia la atención y registra una solución para cada caso.

- En la primera, Luis pulsa **Confirmar solución** y después **Confirmar y cerrar**. La solicitud queda **Cerrada**.
- En la segunda, Luis pulsa **El problema continúa**, escribe el motivo y envía **Reabrir solicitud**. La solicitud queda **Reabierta** y sigue a cargo de Isabel. Desde **Solicitudes asignadas**, Isabel elige **Retomar atención** y puede registrar otra solución. Luis puede confirmar esa nueva solución o reabrir el caso de nuevo.

**Actividad** conserva el autor, la fecha, las soluciones y el motivo de cada reapertura. Las solicitudes resueltas quedan esperando la decisión del solicitante. **Cerrada** es el estado final.

La campana avisa al solicitante a partir de las 9:00 a. m. del tercer y séptimo día hábil siguiente a la solución, en la zona `America/Bogota`. El backend revisa los vencimientos cada 15 minutos. Cuenta de lunes a viernes y omite las fechas que se indiquen en `RECORDATORIOS_FESTIVOS`, una lista de fechas `AAAA-MM-DD` separadas por comas.

Cada aviso se emite una vez por revisión mientras la solución correspondiente espera confirmación. Al registrar otra solución comienza un nuevo plazo. Si el backend estuvo detenido, emite los avisos vencidos que sigan pendientes en la siguiente revisión. El cierre sigue dependiendo de la confirmación del solicitante.

### Disponibilidad y reasignación

En **Mi perfil**, cada responsable indica su disponibilidad para recibir casos nuevos. Coordinación ve las personas disponibles de la categoría, ordenadas por carga activa. Las asignaciones vigentes se conservan al cambiar la disponibilidad.

Cada responsable tiene tres cupos. **Asignada**, **En proceso** y **Reabierta** ocupan un cupo. Al registrar una solución, el caso pasa a **Resuelta · Esperando confirmación** y libera el cupo. Si el solicitante lo reabre, vuelve a contar para la persona asignada. Una reapertura puede superar el límite. Mientras la carga esté en el límite o por encima, **Mi perfil** muestra **Ocupada** y coordinación solo ofrece a quienes todavía tienen cupos.

Desde un caso **En proceso**, la persona asignada puede pedir un límite temporal de uno o dos cupos y explicar el motivo. Otra cuenta de coordinación aprueba o rechaza en el detalle. La reducción aprobada termina al resolver o transferir el caso. **Actividad** registra la petición, la decisión y el fin del ajuste. La disponibilidad manual de **Mi perfil** se aplica por separado.

1. En una solicitud asignada, en proceso o reabierta, el responsable pulsa **Pedir reasignación** y registra el motivo.
2. Coordinación identifica **Reasignación pendiente** en su bandeja, abre el detalle y elige **Reasignar**. Selecciona a otra persona disponible de la misma categoría y confirma el cambio.
3. El caso mantiene su estado. En **Actividad** quedan el motivo, el autor y la fecha de la petición, y el cambio de responsable con su autor y fecha. Si la persona asignada resuelve el caso mientras espera, la petición queda sin efecto y el historial lo registra.

En esta versión, varias personas pueden atender la misma categoría, incluso si pertenecen a áreas distintas. Cada solicitud tiene una categoría principal y una persona responsable. Si hacen falta aportes de otras áreas al mismo tiempo, la persona asignada sigue coordinando el caso y registrando la solución.

### Configuración de la base de datos

| Uso | Base predeterminada | Variables de entorno |
| --- | --- | --- |
| Desarrollo | `lualmara_solutions` | `DB_PASSWORD`, `DB_URL` y `DB_USER` |
| Pruebas de integración | `lualmara_solutions_test` | `TEST_DB_PASSWORD`, `TEST_DB_URL` y `TEST_DB_USER` |

Para una instalación nueva, crea la base vacía e inicia el backend. Las migraciones están en `backend/src/main/resources/db/migration` y el historial queda en `public.flyway_schema_history`.

Para adoptar una base de desarrollo que ya tiene `public.solicitudes` creada con el `schema.sql` anterior, inicia el backend una vez con `DB_ADOPT_LEGACY_SCHEMA=true` en la configuración de IntelliJ. Cuando el historial muestre las migraciones aplicadas, retira esa variable. Para reproducir la adopción en una base de pruebas, usa `TEST_DB_ADOPT_LEGACY_SCHEMA=true`.

Para ejecutar las pruebas, crea primero `lualmara_solutions_test` o apunta `TEST_DB_URL` a otra base de pruebas. Configura `TEST_DB_PASSWORD` en tu entorno local y ejecuta la suite desde `backend`.

```powershell
Set-Location backend
.\gradlew.bat test
```

### Probar la API desde PowerShell

Consulta el [contrato OpenAPI](../backend/src/main/resources/static/openapi.yaml) para los parámetros, los códigos de respuesta y las reglas de acceso. El ejemplo inicia sesión con el usuario corto y crea una solicitud propia.

```powershell
$base = 'http://127.0.0.1:8080'
$credencial = Get-Credential -Message 'Escribe el usuario corto y la contraseña'
Invoke-WebRequest "$base/api/sesion/csrf" -SessionVariable sesion | Out-Null
$token = $sesion.Cookies.GetCookies([uri]$base)['XSRF-TOKEN'].Value
Invoke-WebRequest "$base/api/sesion/entrar" -WebSession $sesion -Method Post `
  -ContentType 'application/x-www-form-urlencoded' -Headers @{ 'X-XSRF-TOKEN' = $token } `
  -Body @{ username = $credencial.UserName; password = $credencial.GetNetworkCredential().Password } | Out-Null

Invoke-RestMethod "$base/api/sesion/perfil" -WebSession $sesion
Invoke-RestMethod "$base/api/categorias" -WebSession $sesion
$token = $sesion.Cookies.GetCookies([uri]$base)['XSRF-TOKEN'].Value
Invoke-RestMethod "$base/api/solicitudes" -WebSession $sesion -Method Post `
  -ContentType 'application/json' -Headers @{ 'X-XSRF-TOKEN' = $token } `
  -Body '{"titulo":"Problema de acceso","descripcion":"El formulario rechaza mis datos.","categoria":"ACCESO_CUENTAS"}'
Invoke-RestMethod "$base/api/solicitudes?ambito=PROPIAS&categoria=ACCESO_CUENTAS&estado=PENDIENTE&pagina=0&tamano=5" -WebSession $sesion

Invoke-WebRequest "$base/api/sesion/salir" -WebSession $sesion -Method Post `
  -Headers @{ 'X-XSRF-TOKEN' = $token } | Out-Null
```

### Practicar SQL en pgAdmin

Abre **Query Tool** en `lualmara_solutions` y ejecuta una consulta a la vez. Para el listado, compara los IDs que devuelve PostgreSQL con los del GET filtrado de PowerShell.

```sql
-- Consultar una solicitud por ID.
SELECT id, titulo, descripcion, estado, fecha_creacion
FROM public.solicitudes
WHERE id = 1;

-- Primera página filtrada con un tamaño de cinco filas.
SELECT id, titulo, descripcion, estado, fecha_creacion
FROM public.solicitudes
WHERE estado = 'PENDIENTE'
ORDER BY fecha_creacion DESC, id DESC
LIMIT 5 OFFSET 0;

-- Total de elementos para ese filtro, antes de paginar.
SELECT COUNT(*) AS total_elementos
FROM public.solicitudes
WHERE estado = 'PENDIENTE';

-- Contar solicitudes por estado.
SELECT estado, COUNT(*) AS total
FROM public.solicitudes
GROUP BY estado
ORDER BY estado;

-- Revisar el plan de ejecución de la primera página.
EXPLAIN (ANALYZE, BUFFERS)
SELECT id, titulo
FROM public.solicitudes
WHERE estado = 'PENDIENTE'
ORDER BY fecha_creacion DESC, id DESC
LIMIT 20;
```

Para consultar la segunda página, cambia `pagina` a `1` en el GET y `OFFSET` a `5` en SQL. Para comparar el listado completo, omite `estado` en el GET y la condición `WHERE` en la consulta de listado y en el conteo.
