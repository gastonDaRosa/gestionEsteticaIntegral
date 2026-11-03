# Primera configuración de profesionales y servicios reservables

Este incremento permite que una cuenta `ADMIN` configure, desde
`/admin/profesionales`, la oferta mínima que CU02 necesita para aceptar una
reserva: ficha `Professional` vinculada a una cuenta `ADMIN` o `COLLABORATOR`
activa, servicio publicado asignado mediante `ProfessionalService` y horario
habitual semanal mediante `ProfessionalAvailability`.

La agenda del centro se configura por separado en `/admin/agenda`. Una
asignación no ofrece turnos hasta que el horario del profesional y el del
centro admitan el tratamiento completo. CU02 verifica de nuevo todas las
reglas al guardar la reserva.

## API administrativa

Todas las rutas requieren `Authorization: Bearer <JWT>` de una cuenta `ADMIN`
activa. El prefijo es `/api/v1/admin/professionals`.

| Método | Ruta | Uso |
| --- | --- | --- |
| GET | `/` | Lista fichas, servicios asignados y franjas semanales. |
| GET | `/eligible-users` | Lista cuentas Admin/Colaborador activas sin ficha profesional. |
| POST | `/` | Crea ficha con `userId` y `name`. |
| POST | `/{id}/services` | Asigna un servicio publicado con `serviceId`; crea una oferta `GENERAL`. |
| POST | `/{id}/weekly-slots` | Agrega franja habitual con día ISO 1–7, horas y vigencia. |

Ejemplos de cuerpos para las tres operaciones de creación:

```json
{"userId":"<UUID de cuenta Admin o Colaborador>","name":"Leniza Acuña"}
```

```json
{"serviceId":"<UUID de servicio publicado>"}
```

```json
{"weekday":1,"startTime":"09:00","endTime":"17:00",
 "effectiveFrom":"2026-11-02","effectiveUntil":null}
```

Cada creación devuelve `201` y el identificador del recurso. Una cuenta no
puede tener dos fichas profesionales; tampoco se duplica la asignación del
mismo servicio. Se rechazan franjas semanales superpuestas en la misma
vigencia. Las validaciones de rol y estado se aplican en el backend, incluso
si el formulario ocultara una opción.

## Alcance siguiente

Esta primera versión agrega horarios habituales `GENERAL`. La configuración
administrativa de ventanas puntuales o semanales de un tratamiento
`SPECIFIC_WINDOWS`, así como la modificación o deshabilitación de franjas,
queda para otro incremento. También falta publicar la consulta de ofertas y
horarios de CU01 y enlazarla con `/reservar`. Crear una reserva deja el turno
pendiente; pago, aprobación y vencimiento automático se gestionan en sus casos
de uso correspondientes.
