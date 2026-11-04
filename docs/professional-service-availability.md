# Configuración de profesionales y horarios de servicios

Una cuenta `ADMIN` configura, desde
`/admin/profesionales`, la oferta mínima que CU02 necesita para aceptar una
reserva: ficha `Professional` vinculada a una cuenta `ADMIN` o `COLLABORATOR`
activa y servicio publicado asignado mediante `ProfessionalService`. La
asignación usa `CENTER_HOURS` por defecto: toma en tiempo real las franjas ya
configuradas en la agenda del centro, sin copiar horarios ni exigir una carga
semanal adicional para cada profesional.

La agenda del centro se configura por separado en `/admin/agenda`. Una
asignación `CENTER_HOURS` ofrece turnos cuando la agenda del centro admite el
tratamiento completo. Para un horario propio por tratamiento se elige
`SPECIFIC_WINDOWS` y se publica una o más franjas semanales, mensuales o de fecha puntual
de ese servicio. Las franjas recurrentes tienen fecha de comienzo y fin opcional;
las puntuales se cargan para un día específico. Pueden estar fuera del
horario habitual del centro, pero respetan bloqueos y restricciones. Las
asignaciones anteriores `GENERAL` conservan su comportamiento: comparten las
franjas `ProfessionalAvailability` del profesional y se intersectan con el
horario del centro. CU02 verifica de nuevo todas las reglas al guardar.
El horario habitual pertenece a la ficha del profesional elegido: Admin puede
editar cualquier ficha y Colaborador solo la propia.

En `/admin/profesionales`, la lista y las franjas se muestran dentro de cada
servicio del profesional seleccionado. Al cambiar de profesional cambia toda
esa lista. Un `COLLABORATOR` solo ve su propia ficha y puede gestionar sus
horarios habituales y sus ventanas propias; solo `ADMIN` crea fichas, asigna
servicios y modifica la agenda del centro. El colaborador puede ver las
franjas del centro, pero no editarlas.

## API de horarios

Todas las rutas requieren `Authorization: Bearer <JWT>` de una cuenta activa.
El prefijo es `/api/v1/admin/professionals`. Las operaciones de horario
aceptan `ADMIN` para cualquier profesional y `COLLABORATOR` solamente para
la ficha vinculada a su cuenta.

| Método | Ruta | Uso |
| --- | --- | --- |
| GET | `/` | Admin recibe todas las fichas; Colaborador recibe solo la suya. |
| GET | `/eligible-users` | Solo Admin: cuentas activas sin ficha profesional. |
| POST | `/` | Solo Admin: crea ficha con `userId` y `name`. |
| POST | `/{id}/services` | Solo Admin: asigna servicio publicado; `availabilityMode` predeterminado `CENTER_HOURS`. |
| PUT | `/{id}/services/{offeringId}/availability-mode` | Cambia el tipo de horario y conserva inactivas las franjas propias anteriores. |
| POST/PUT/PATCH | `/{id}/services/{offeringId}/weekly-windows[/{windowId}]` | Agrega, edita o activa/desactiva una franja semanal o mensual del servicio. `weekOfMonth` vacío significa semanal; 1 a 5 indica el ordinal mensual del día elegido. |
| POST/PUT/PATCH | `/{id}/services/{offeringId}/dated-windows[/{windowId}]` | Agrega, edita o activa/desactiva una fecha puntual del servicio. |
| DELETE | `/{id}/services/{offeringId}/weekly-windows/{windowId}` | Borra una franja recurrente si no compromete reservas futuras vigentes. |
| DELETE | `/{id}/services/{offeringId}/dated-windows/{windowId}` | Borra una fecha puntual si no compromete reservas futuras vigentes. |
| POST/PUT/PATCH | `/{id}/weekly-slots[/{slotId}]` | Agrega, edita o activa/desactiva una franja compartida para ofertas `GENERAL`. |

Ejemplos de cuerpos para crear una ficha, asignar un servicio y publicar una
franja propia o habitual:

```json
{"userId":"<UUID de cuenta Admin o Colaborador>","name":"Leniza Acuña"}
```

```json
{"serviceId":"<UUID de servicio publicado>","availabilityMode":"CENTER_HOURS"}
```

```json
{"weekday":1,"startTime":"09:00","endTime":"17:00",
 "effectiveFrom":"2026-11-02","effectiveUntil":null}
```

Para una franja mensual, se envía el mismo cuerpo con `"weekOfMonth":3`;
por ejemplo, junto con `"weekday":2` representa el tercer martes de cada mes.
Si un mes no tiene un quinto día de la semana elegido, ese mes no ofrece la
franja. Las reglas semanales existentes conservan `weekOfMonth` vacío.

```json
{"startsAt":"2026-11-25T09:00","endsAt":"2026-11-25T17:00"}
```

Para activar o desactivar una franja existente se envía `{"published":true}`
o `{"published":false}` por `PATCH` a su identificador. En el horario
habitual compartido se usa `{"enabled":true}` o `{"enabled":false}`.

Cada creación devuelve `201` y el identificador del recurso. Una cuenta no
puede tener dos fichas profesionales; tampoco se duplica la asignación del
mismo servicio. Se rechazan franjas semanales superpuestas en la misma
vigencia. Las validaciones de rol y estado se aplican en el backend, incluso
si el formulario ocultara una opción. El cambio de modo y la modificación o
desactivación de franjas publicadas se rechazan cuando existen reservas
futuras vigentes del servicio; primero deben resolverse. Al salir de
`SPECIFIC_WINDOWS`, las franjas propias se despublican sin borrarse. Al volver
a ese modo pueden reactivarse individualmente.

Un administrador puede quitar una asignación con `DELETE
/api/v1/admin/professionals/{professionalId}/services/{offeringId}`. La asignación
se desactiva sin borrar su historial; se rechaza con `409` si conserva
reservas futuras vigentes. El mismo servicio puede asignarse nuevamente.

Las bases PostgreSQL creadas antes de `CENTER_HOURS` conservan una restricción
que solo admite los dos modos anteriores. Aplicar una vez
[`2026-11-03-professional-service-availability-mode.sql`](2026-11-03-professional-service-availability-mode.sql)
antes de cambiar el modo en esas bases. Al incorporar Flyway en #103, integrar
esta corrección como migración versionada.
La regla mensual añade una columna nullable; su SQL para bases existentes está
en [`2026-11-03-monthly-service-availability.sql`](2026-11-03-monthly-service-availability.sql).

## Alcance siguiente

Esta versión no permite marcar una franja como exclusiva para el profesional;
esa regla requerirá validar también las reservas de sus otros servicios.
También falta publicar la consulta de ofertas y
horarios de CU01 y enlazarla con `/reservar`. Crear una reserva deja el turno
pendiente; pago, aprobación y vencimiento automático se gestionan en sus casos
de uso correspondientes.
