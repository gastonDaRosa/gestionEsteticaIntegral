const STATUS = {
  PENDING_ADMIN_APPROVAL: ['Pendiente de aprobación administrativa', 'La administradora debe aprobar la reserva. No se requiere anticipo.'],
  PENDING_PAYMENT: ['Pendiente de comprobante', 'Presentá el comprobante antes de que venza la retención del horario.'],
  PENDING_TRANSFER_VALIDATION: ['Transferencia en revisión', 'Recibimos el comprobante. Leniza confirmará el pago al verificar su cuenta bancaria.'],
  PENDING_CASH_APPROVAL: ['Pendiente de aprobación', 'La estética debe aprobar el turno. El pago en efectivo se realizará al asistir.'],
  CONFIRMED: ['Turno confirmado', 'Tu reserva está confirmada.'],
  EXPIRED: ['Solicitud vencida', 'El plazo de retención terminó y el horario ya no está reservado.'],
  PAYMENT_REJECTED: ['Pago rechazado', 'Mercado Pago no completó el cobro. El horario quedó libre; elegí otro turno si querés intentar nuevamente.'],
  CANCELLED_BY_CLIENT: ['Reserva cancelada', 'Cancelaste esta reserva.'],
  CANCELLED_BY_BUSINESS: ['Reserva cancelada por la estética', 'La estética canceló esta reserva.'],
  PENDING_ATTENDANCE_CONFIRMATION: ['Atención por confirmar', 'El resultado de la atención está pendiente de registro.'],
  ATTENDED: ['Atención realizada', 'La atención se registró como realizada.'],
  NO_SHOW: ['Inasistencia registrada', 'La atención se registró como inasistencia.'],
};

export function bookingStatusInfo(booking) {
  if (booking?.paymentStatus === 'APPROVED_BUT_BLOCKED') {
    return ['Pago aprobado, turno no disponible',
      'El pago llegó después del vencimiento y el horario ya no estaba libre. La administración revisará cómo resolverlo.'];
  }
  if (booking?.paymentStatus === 'REJECTED') {
    return STATUS.PAYMENT_REJECTED;
  }
  if (booking?.paymentMethod === 'MERCADO_PAGO' && booking.status === 'PENDING_PAYMENT') {
    return ['Pago en línea pendiente', 'La reserva se confirmará cuando Mercado Pago verifique el cobro.'];
  }
  return STATUS[booking?.status] || ['Estado de la reserva', 'Consultá con la estética por esta reserva.'];
}
