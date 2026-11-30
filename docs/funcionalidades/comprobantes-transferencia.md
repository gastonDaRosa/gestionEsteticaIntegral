# Comprobantes de transferencia: consulta, historial y revisión tardía

Cómo se consultan los comprobantes después de subirlos y cómo ADMIN resuelve una
transferencia, en plazo (Pendientes) o con la reserva vencida. La subida no cambia.
La verificación en Azure de la issue #24 está en
[pruebas/issue-24-comprobantes-azure.md](../pruebas/issue-24-comprobantes-azure.md).

## Quién ve qué

| Acceso | ADMIN | Colaborador | Clienta |
| --- | --- | --- | --- |
| Archivo `GET /api/v1/transfer-proofs/{proofId}/file` | Todos | Los de reservas de su profesional | Los de sus reservas |
| Archivo `GET /api/v1/admin/transfers/{proofId}/file` | Todos | 403 | 403 |
| Comprobantes en el historial de Agenda (`/staff/bookings`) | Todas las reservas | Reservas de su profesional | — |
| Comprobantes en el detalle de la reserva (`/bookings/{id}`) | — | — | Sus reservas |
| Historial paginado `GET /api/v1/admin/transfers` | Sí | 403 | 403 |
| Aprobar, rechazar o revisión tardía | Sí | 403 | 403 |

- A quien no tiene permiso sobre un comprobante, el endpoint compartido le
  responde 404 "Comprobante no encontrado", sin revelar si existe.
- Si el comprobante existe pero falta su archivo: 404 con `code`
  `PROOF_FILE_MISSING`; el backend lo registra como error con el `proofId`.
- Ninguna respuesta incluye la ruta interna del archivo.
- Los comprobantes no se editan ni se borran. La clienta solo puede subir uno
  mientras la reserva espera el pago; después de confirmada, una nueva carga
  responde 422 y, si ya hay pago registrado, 409.

## Pantallas

- **Pendientes, Historial y modal de la Agenda semanal**: "Ver comprobante"
  abre el visor con vista previa y descarga. Si una reserva tiene varios
  comprobantes (registros históricos), se numeran con su estado.
- **Detalle de la reserva de la clienta** (`/mis-turnos/:id`): debajo de los
  enlaces de calendario, los comprobantes enviados, solo para ver o descargar.
- **Comprobantes** (menú solo ADMIN, `/admin/comprobantes`): todos los
  comprobantes, 20 por página, filtrables por estado del comprobante y de la
  reserva. En los rechazados se muestra quién lo rechazó y el motivo, o "No
  registrado" si el registro histórico no lo tiene. Cambiar un filtro vuelve a la primera página. Orden: envío más
  reciente primero y, a igual fecha, por identificador.

El historial de Agenda no usa esta paginación: sigue trayendo todos los
comprobantes de cada reserva que muestra.

## Revisión ordinaria (Pendientes)

Validación completa en
[pruebas/issue-26-revision-transferencias.md](../pruebas/issue-26-revision-transferencias.md).

- Aprobar confirma la reserva (si la retención sigue en plazo), aprueba el pago y
  acepta el comprobante. Se audita `Booking:CONFIRM` con el responsable.
- Rechazar exige un motivo de hasta 500 caracteres. Rechaza el comprobante y el
  pago, cancela la reserva (`CANCELLED_BY_BUSINESS`) y libera el horario.
- El rechazo audita `Booking:REJECT_TRANSFER` con el ADMIN autenticado, el
  motivo y los estados anterior y nuevo de reserva, comprobante y pago. Todo
  queda en una transacción: si algo falla, se revierte.
- Si la transferencia ya no está pendiente (otra resolución, vencimiento o
  cancelación), responde 422 `TRANSFER_NOT_PENDING` sin cambios, y Pendientes
  recarga la bandeja.

## Revisión tardía (reservas vencidas)

Regla confirmada por el usuario el 24/11/2026. Se inicia desde Comprobantes con
"Revisar transferencia vencida", disponible cuando el comprobante sigue sin
revisar y la reserva venció (estado `EXPIRED` o plazo cumplido antes de que el
proceso automático la marque). ADMIN debe tildar que verificó la acreditación
antes de confirmar.

`POST /api/v1/admin/transfers/{proofId}/late-approval`:

| Situación | Respuesta | Cambios |
| --- | --- | --- |
| Turno futuro y horario disponible | 200 `CONFIRMED` | Reserva `CONFIRMED`, pago aprobado, comprobante aceptado, auditoría con el actor, un evento de confirmación |
| Reintento de una revisión ya completada | 200 `ALREADY_CONFIRMED` | Ninguno |
| El turno ya pasó | 409 `LATE_TRANSFER_SLOT_PASSED` | Ninguno; coordinar con la clienta |
| Horario ocupado, bloqueado o servicio/profesional deshabilitado | 409 `LATE_TRANSFER_SLOT_UNAVAILABLE` | Ninguno; coordinar con la clienta |
| Comprobante ya rechazado (o aceptado sin reserva confirmada) | 422 `TRANSFER_ALREADY_REVIEWED` | Ninguno |
| Reserva cancelada o cerrada | 422 `LATE_TRANSFER_NOT_ALLOWED` | Ninguno |
| Todavía en plazo | 422 `TRANSFER_NOT_EXPIRED` | Ninguno; usar Pendientes |

- La aprobación ordinaria de Pendientes sigue rechazando una retención vencida
  (`BOOKING_HOLD_EXPIRED`); la revisión tardía es una operación aparte.
- No crea otra reserva ni otro pago, y conserva los importes acordados.
- No hay devoluciones automáticas.
- La disponibilidad se revalida con `AgendaService.availableForLatePayment`:
  horarios del centro y de la profesional, bloqueos, servicio publicado,
  oferta habilitada, profesional activa y conflictos con otras reservas. No se
  exige la antelación mínima, como en los pagos en línea tardíos. No pasa por el
  flujo de Mercado Pago.
- Si el plazo estaba cumplido pero la reserva seguía en revisión, el
  vencimiento se registra en la misma transacción con el actor; si algo falla,
  se revierte todo.
- Orden de bloqueos: configuración de agenda, comprobante y reserva. Las
  reservas nuevas, las reprogramaciones y la continuación de pagos en línea
  también bloquean primero la agenda. La aprobación y el rechazo ordinarios
  bloquean el comprobante y después la reserva, y validan el estado de la
  reserva con ese bloqueo. El vencimiento automático y las cancelaciones bloquean
  la reserva y no el comprobante.
