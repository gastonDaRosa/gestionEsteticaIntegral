# Reprogramación administrativa de reservas (CU31, issue #35)

Desde la vista semanal de agenda, abrí una reserva confirmada, elegí
**Reprogramar**, seleccioná fecha y horario y revisá el resumen antes de
confirmar. Puede hacerlo un administrador o el colaborador que sea el
profesional asignado, antes de que empiece el turno original. El servicio
de la reserva debe seguir activo.

## API

- `GET /api/v1/staff/bookings/{id}/reschedule?date=AAAA-MM-DD` devuelve
  el turno vigente y los horarios disponibles del profesional y servicio.
- `POST /api/v1/staff/bookings/{id}/reschedule` recibe
  `expectedStartsAt` (inicio mostrado en el resumen) y `startsAt` (destino),
  en hora local del negocio. Devuelve la reserva actualizada y
  `noticeQueued`, que informa si se registró el aviso operativo.

La transacción protege agenda y reserva, conserva el identificador y
los vínculos económicos, y registra la modificación en `audit_logs`.
Ante un conflicto, se conserva el horario original y se pueden volver
a consultar los destinos. El registro del aviso ocurre después de
guardar el cambio. Si falla, la agenda muestra una advertencia y el
turno conserva su nuevo horario. El envío externo corresponde a CU49.

## Pruebas

`BookingRequestServiceIntegrationTest` cubre la elegibilidad, el acceso
del profesional asignado, el cambio sobre la misma reserva y la
liberación del horario anterior con PostgreSQL mediante Testcontainers.
`BookingRescheduleDialog.test.jsx` verifica la revisión del destino y
el envío de la confirmación desde la agenda.

## Procedimiento operativo

Pasos para el personal, efectos sobre pagos y retenciones y escenarios de demostración: [procedimientos de operación administrativa](../operacion/procedimientos-administrativos.md).
