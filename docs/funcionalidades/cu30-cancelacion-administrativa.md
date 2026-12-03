# Cancelación administrativa de reservas (CU30, issue #34)

Desde **Agenda → Semana**, abrí la reserva y elegí **Cancelar reserva**. Puede hacerlo cualquier administrador o el colaborador asignado al turno. Se admiten reservas confirmadas futuras y solicitudes futuras cuya retención sigue vigente, hasta el inicio del turno, en la zona horaria del negocio.

El resumen muestra la reserva vigente, los pagos registrados y las sesiones de cuponera reservadas cuando correspondan. Ingresá el motivo y elegí si las sesiones reservadas se liberan o se consumen. Si cambió el horario, estado, pago, comprobante o saldo reservado desde la consulta, revisá el resumen actualizado antes de confirmar de nuevo.

La reserva cancelada queda en el historial como **Cancelada por la estética**. Se libera el turno y se guardan el responsable, motivo, fecha y valores previos. Los movimientos de cuponera y el evento de aviso quedan en la misma transacción. El envío externo corresponde a la integración de notificaciones. Si falta el teléfono, el evento queda registrado y la agenda lo indica.

## Devoluciones

Los pagos acreditados de una reserva cancelada por la estética aparecen en **Pendientes → Devoluciones pendientes**. La acción **Ver cancelación** muestra el turno original, el responsable, la fecha, el motivo y el pago acreditado. Luego de devolver todo el importe acreditado de un pago por el medio que corresponda, un administrador registra la referencia. El sistema conserva el pago y sus comprobantes y registra el importe, fecha y responsable de la devolución. Si un comprobante pendiente se acredita después, se puede revisar desde **Comprobantes** y el importe pasa a devoluciones pendientes sin reactivar la reserva.

## Pruebas

Verificar con una cuenta administradora y dos colaboradoras que únicamente la profesional asignada y la administradora puedan cancelar. Abrir dos sesiones sobre una misma reserva, acreditar un pago entre la consulta y la confirmación y verificar que el primer intento devuelve el resumen actualizado. Cancelar, comprobar que el turno desaparece de la semana y permanece en el historial, y solicitar nuevamente el mismo horario. Registrar una devolución y comprobar que sale de pendientes. Para una reserva con cuponera, verificar el movimiento según la elección y que no se repite al reenviar la solicitud.

## Procedimiento operativo

Pasos para el personal, efectos sobre pagos y retenciones y escenarios de demostración: [procedimientos de operación administrativa](../operacion/procedimientos-administrativos.md).
