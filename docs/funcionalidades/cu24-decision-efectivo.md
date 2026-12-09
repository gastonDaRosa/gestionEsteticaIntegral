# Resolución de solicitudes de efectivo al asistir (CU24, issue #36)

En **Pendientes**, seleccioná una solicitud de efectivo al asistir. La tarjeta
muestra el plazo de retención, las reservas anteriores y las inasistencias.
Los administradores ven el historial general. Los colaboradores ven los
antecedentes de sus propias reservas profesionales. La ficha integral del
cliente corresponde a CU33.

**Rechazar** abre una confirmación con un motivo opcional de hasta 500
caracteres. La decisión queda como `CASH_REJECTED`, conserva el registro de
la reserva y libera el horario. La auditoría guarda el responsable,
el momento y el motivo si se indicó. La aprobación sigue usando CU46
y el cobro queda pendiente al asistir.

## API

`POST /api/v1/staff/bookings/{id}/reject-cash` recibe
`{"reason":"Motivo opcional"}` o `{}` y devuelve HTTP 204.
Un administrador puede resolver cualquier solicitud y un colaborador
las de su propio profesional. El servidor vuelve a comprobar que el medio
sea efectivo, que la decisión siga pendiente y que la retención esté
vigente. Una decisión previa devuelve un conflicto con su resultado.

La decisión se guarda antes de generar el aviso operativo. Si el cliente
tiene teléfono, se registra una notificación de aprobación o rechazo.
Un fallo de registro se informa en el log y, si la base está disponible,
queda auditado para seguimiento. El envío y los reintentos de comunicación
se completan en CU49. El detalle web de la solicitud rechazada indica al
cliente que puede volver a reservar con otro medio de pago.

## Verificación

`BookingRequestServiceIntegrationTest` cubre autorización, liberación
del horario, auditoría y la carrera entre aprobar y rechazar sobre
PostgreSQL con Testcontainers. `AdminPanelPages.test.jsx` cubre
confirmación, motivo opcional y actualización de la bandeja.

## Procedimiento operativo

Pasos para el personal, efectos sobre pagos y retenciones y escenarios de demostración: [procedimientos de operación administrativa](../operacion/procedimientos-administrativos.md).
