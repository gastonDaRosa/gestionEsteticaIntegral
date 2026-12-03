# Registrar administrativamente una reserva (CU29, issue #33)

En **Agenda → Registrar reserva**, buscá al cliente por nombre, teléfono o correo. Elegí una ficha existente o registrá nombre y al menos un teléfono o correo. El sistema verifica contactos coincidentes antes de guardar. Las fichas nuevas se guardan como administrativas, sin credenciales ni invitaciones. El alta del cliente se confirma por separado y el diálogo indica cuándo la ficha ya quedó guardada.

Elegí servicio, profesional, fecha y un horario de la agenda. El resumen usa la hora de Uruguay y muestra el precio, las condiciones del servicio, el importe requerido y el saldo. Si el horario se ocupa o cambian las condiciones, el diálogo vuelve a la selección de horarios y actualiza la agenda.

## Propuesta para T301

- La reserva se registra como `CONFIRMED`, con auditoría del usuario responsable y la fecha en la misma transacción.
- Si el importe exigido según la configuración del servicio es cero, se registra con `NO_UPFRONT`, sin fila de pago. El precio sigue siendo saldo pendiente cuando es mayor que cero.
- Si el servicio exige seña o pago total, el personal debe confirmar que recibió en efectivo el importe exacto mostrado. El backend calcula el importe y registra un pago `CASH` aprobado por la seña o el total que corresponda. Esta constancia representa efectivo ya recibido por el personal. Si todavía no recibió el dinero, la reserva no puede finalizarse por este flujo.
- El cálculo de horarios aplica la misma grilla, antelación, duración, espera y restricciones de CU02. La confirmación vuelve a comprobar las reglas bajo el mismo bloqueo de agenda que usa CU02. La reserva, el pago cuando corresponde y la auditoría se guardan juntos. La ficha previamente creada permanece si falla la reserva.

La administradora puede registrar para cualquier profesional habilitado. El colaborador necesita el permiso **Gestionar agenda** y solo puede registrar turnos propios.

## API

- `GET /api/v1/staff/booking-clients?query=...` y `POST /api/v1/staff/booking-clients` buscan y crean fichas.
- `GET /api/v1/staff/booking-registration/offerings` devuelve las combinaciones de servicio y profesional disponibles para el usuario.
- `GET /api/v1/staff/booking-registration/starts?offeringId=...&date=YYYY-MM-DD` lista inicios del día.
- `GET /api/v1/staff/booking-registration/preview?clientId=...&offeringId=...&startsAt=...` valida y devuelve el resumen.
- `POST /api/v1/staff/booking-registration` requiere cliente, oferta, inicio, versión de condiciones, constancia de efectivo y clave de reintento. La misma solicitud reintentada devuelve la reserva existente.

## Verificación

`StaffBookingRegistrationTest` cubre confirmación sin anticipo y con seña o pago total. `StaffBookingRegistrationDialog.test.jsx` cubre la confirmación del cobro y la recuperación ante un horario ocupado después de crear una ficha. `BookingRequestServiceIntegrationTest` cubre contactos duplicados, permisos, auditoría, reintentos y competencia entre CU02 y CU29 por un turno con PostgreSQL mediante Testcontainers. También comprueba que, si falla la auditoría, se revierten la reserva y el pago y se conserva la ficha que ya se había guardado.

## Procedimiento operativo

Pasos para el personal, efectos sobre pagos y retenciones y escenarios de demostración: [procedimientos de operación administrativa](../operacion/procedimientos-administrativos.md).
