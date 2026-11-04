# Issue #9 — Administración de servicios (CU19)

## Alcance implementado

Un usuario ADMIN puede listar, consultar, crear, editar, publicar y desactivar
servicios desde `/admin/servicios`, conservando las operaciones anteriores. Se
reutiliza `TreatmentService` y se agrega `status` a `services`. La actualización
del modelo está en [la adenda del MER](../backend/src/main/documents/MER-CU19-service-status.md).

## Alcance para la issue

1. Listar y consultar datos y estado de servicios en administración.
2. Crear servicios en borrador y editar sus datos con las validaciones del dominio.
3. Publicar servicios válidos, desactivarlos y republicarlos, con confirmación y
   posibilidad de cancelar antes de enviar la operación.
4. Permitir estas operaciones solo a ADMIN, con autorización en backend y acceso
   visual protegido en frontend.
5. Impedir nuevas reservas de servicios no publicados, sin alterar reservas ni
   otras operaciones existentes. Preparar el filtro de estado para la consulta pública.
6. Actualizar persistencia, contrato API y representación del MER; documentar cómo
   actualizar una base existente sin borrar datos.
7. Probar flujos exitosos, validaciones, permisos, transiciones, conservación del
   historial y rollback ante fallos de persistencia, y registrar evidencia.

Fuera de alcance: eliminación física, gestión de asociaciones con profesionales,
configuración de agenda (#10), interfaz pública del catálogo (#14) y flujo/API de
solicitud de reservas (#15). La restricción de estado en el dominio sí forma parte
de esta issue y debe reutilizarse en esos flujos.

El listado muestra nombre, duración en minutos, precio y seña en pesos uruguayos.
La interfaz contempla carga, listado vacío, reintento de carga, formulario de alta
y edición, cancelación, errores por campo y confirmaciones. Mientras se guarda,
se deshabilitan los controles para evitar solicitudes repetidas.

## Reglas

- Nombre obligatorio, sin espacios como único contenido, hasta 150 caracteres.
- Duración entera positiva, dentro del rango de un Integer de Java.
- Precio y seña obligatorios y no negativos, con hasta diez dígitos enteros y dos
  decimales (`numeric(12,2)`). No se admiten duraciones fraccionarias en JSON.
- Los nombres pueden repetirse: el MER no exige unicidad.
- La seña debe ser menor o igual al precio, tanto al crear como al editar. Se
  valida en dominio, API (400 asociado al campo `currentDeposit`) y formulario.
- Editar el catálogo no cambia importes acordados ni horarios de reservas existentes.
- Estados globales: DRAFT (Borrador), PUBLISHED (Publicado), INACTIVE (Inactivo).
  Registrar crea DRAFT; editar conserva el estado; publicar requiere datos válidos.
- Desactivar no borra relaciones ni cancela reservas. Se permite republicar.
  La habilitación individual `ProfessionalService.enabled` sigue siendo independiente.
- Repetir publicar un publicado o desactivar un inactivo devuelve 409.
- Nuevas reservas con pago o cuponera requieren servicio publicado y profesional
  habilitado; las reservas previas pueden seguir confirmándose y gestionándose.

## Contrato HTTP

`WebConfig` agrega el prefijo `/api/v1` a los controladores.

| Método | URL efectiva                             | Respuesta                                                       |
| ------ | ---------------------------------------- | --------------------------------------------------------------- |
| GET    | `/api/v1/admin/services`                 | 200 con arreglo ordenado por nombre e id, o `[]`                |
| GET    | `/api/v1/admin/services/{id}`            | 200 con servicio, o 404                                         |
| POST   | `/api/v1/admin/services`                 | 201 con servicio e identificador; header Location               |
| PUT    | `/api/v1/admin/services/{id}`            | 200 con servicio actualizado, o 404                             |
| POST   | `/api/v1/admin/services/{id}/publish`    | 200 con estado PUBLISHED; 404, 409 o 422 si no puede publicarse |
| POST   | `/api/v1/admin/services/{id}/deactivate` | 200 con estado INACTIVE; 404 o 409                              |

POST y PUT reciben:

```json
{
  "name": "Limpieza facial",
  "durationMinutes": 60,
  "currentPrice": 1500.0,
  "currentDeposit": 300.0
}
```

Publicar y desactivar no reciben body. La respuesta incluye esos campos, `id`
(UUID) y `status`. Las entradas inválidas producen
400 en formato ProblemDetail; las validaciones de campos incluyen el mapa `errors`.
Las solicitudes requieren `Authorization: Bearer <token propio de la aplicación>`.

## Permisos y dependencia con autenticación

La rama base ya emite y valida JWT mediante `JwtService`, pero no conectaba el
token con Spring Security. Se agrega `AdminServiceJwtFilter`, limitado a la API
`/api/v1/admin/services` y sus rutas hijas. No registra un segundo filtro servlet.

El filtro verifica firma y vencimiento, consulta el usuario por su identificador
y exige que siga ACTIVE. Las autoridades provienen del rol vigente en base de
datos: un bloqueo, baja o cambio de rol tiene efecto sin esperar al vencimiento
del token. Una cuenta ausente o no habilitada se rechaza con 401; CUSTOMER y
COLLABORATOR reciben 403. El controlador también exige ADMIN mediante
`@PreAuthorize`. La gestión general de autenticación sigue correspondiendo a #11;
coordinar este filtro con ese trabajo para evitar duplicación al integrarlo.

El frontend lee el rol del JWT propio únicamente para orientar el acceso visual;
no confía en el perfil de Google para conceder permisos. La autorización definitiva
se realiza en la API. Si recibe 401, ofrece volver al ingreso limpiando la sesión.
Las otras pantallas administrativas siguen siendo placeholders de otras issues.

## Pruebas y ejecución

### Actualizar la base de desarrollo

Detener el backend. Desde PowerShell, en la raíz, aplicar el script sobre la base
local de Docker, ajustando usuario/base si no se usan los valores predeterminados:

```powershell
Get-Content -Raw backend/src/main/documents/migrations/issue-9-service-status.sql | docker compose -f docker/docker-compose.yml exec -T postgres psql -v ON_ERROR_STOP=1 -U estetica_admin -d estetica_db
```

El script es transaccional y repetible. No borra ni publica automáticamente los
servicios anteriores: quedan DRAFT y deben revisarse y publicarse desde la UI.
En una base nueva, Hibernate crea el campo con el mismo valor por defecto. La
actualización de esquema de desarrollo (`ddl-auto: update`) también conoce ese
default; el script explícito deja documentada la actualización para bases existentes.
No se aplicó este script sobre la base del usuario durante la implementación.

### Integración con #14 y #15

El repositorio ofrece `findByStatusOrderByNameAscIdAsc(PUBLISHED)` para la consulta
pública. Los constructores de nuevas reservas verifican el estado publicado.
Al implementar la transacción de reserva en #15 se debe volver a leer el estado
vigente y coordinar el acceso concurrente con los cambios del catálogo; estas
pruebas no acreditan carreras entre transacciones en PostgreSQL.

No se copiaron las fixtures de #8, cuyo PR permanece independiente.

Desde `backend`, con Maven 3.9+ y JDK 25 (`mvn -version`):

```powershell
mvn test
```

Las pruebas activan el perfil `test`, usan H2 en memoria y revierten los datos al
terminar cada escenario. `AdminServiceIntegrationTest` simula únicamente el
decoder de Google; la API, JWT propio, filtros, permisos y repositorios son reales.
No requiere PostgreSQL ni cuentas de Google. Casos cubiertos:

- Alta, consulta y edición, recargando desde la base para comprobar persistencia.
- Listado vacío, orden alfabético y nombres repetidos.
- Datos inválidos, importes fuera del modelo y duración fraccionaria.
- Servicios inexistentes.
- Solicitudes anónimas y tokens inválidos.
- Rechazo de CUSTOMER y COLLABORATOR para lectura, alta y edición.
- Cuenta bloqueada y rol revocado después de emitir el JWT.
- Conservación de precio, seña e inicio/fin de una reserva al editar el servicio.
- Publicación, desactivación y republicación persistidas, filtro de publicados,
  conflictos de estado y rechazo de publicación con datos anteriores inválidos.
- Rechazo de nuevas reservas de servicios borrador/inactivos, sin impedir gestionar
  las anteriores; independencia de la habilitación por profesional.
- Rollback real tras un fallo forzado después de escribir SQL en alta, edición,
  publicación y desactivación.

Desde `frontend`, instalar dependencias con `npm.cmd ci` si hace falta:

```powershell
npm.cmd test
npm.cmd run lint
npm.cmd run build
```

Las pruebas de React comprueban acceso, carga, listado vacío, creación, edición,
cancelación, validaciones, reintento y permisos revocados. También prueban la
lectura del rol del JWT y su eliminación al salir.

Para revisión manual, levantar PostgreSQL y backend según el README, y ejecutar
`npm.cmd run dev`. Usar una cuenta ADMIN habilitada que exista en el entorno;
el registro público sigue creando CUSTOMER. Esta issue no crea administradores
ni permite elevar privilegios desde el frontend. Entrar a `/admin/servicios`,
crear un servicio, recargar, editarlo, publicar, desactivar y republicar. Comprobar
las confirmaciones y su cancelación sin enviar cambios. Repetir el acceso
con cliente y sin sesión para comprobar la protección.

## Evidencia

Validación local del 30/10/2026:

- Backend: `mvn test` con JDK 25, 50 pruebas aprobadas, sin errores ni fallos.
- Frontend: `npm.cmd test`, 39 pruebas aprobadas.
- ESLint: sin errores; permanece la advertencia existente de Fast Refresh en
  `AuthContext.jsx`.
- Producción: `npm.cmd run build`, compilación correcta.
- `git diff --check`: sin errores de espacios.
- La revisión visual en Browser no pudo realizarse por un error de conexión de
  la herramienta. Las interacciones administrativas se verificaron mediante las
  pruebas de componentes; queda disponible el recorrido manual descrito arriba.
- El script SQL no se ejecutó contra PostgreSQL: Docker no está disponible en el
  entorno de herramientas. Se entrega para validación en la base local; no se
  modificaron datos del usuario.
- RNF06: no se acredita rendimiento bajo carga; la especificación recibida no
  establece un umbral ni una carga concretos para medirlo. Deben acordarse antes
  de realizar esa validación.
