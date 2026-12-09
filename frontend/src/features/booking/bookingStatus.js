// @ts-check
// Única tabla de estados de reserva: texto para la clienta y color en el sitio y en el panel.
// Si el backend agrega un estado, se suma una fila acá y todas las pantallas lo muestran igual.

/** Familias de color del sitio de clientas. */
export const TONES = Object.freeze({
  ACTION: 'action', // falta algo de la clienta (pagar, subir comprobante)
  WAITING: 'waiting', // espera a la estética
  OK: 'ok', // confirmado o realizado
  CLOSED: 'closed', // vencido, cancelado, rechazado o inasistencia
});

/** Colores del panel (componente StatusBadge). */
export const PANEL_TONES = Object.freeze({
  WARNING: 'warning', SUCCESS: 'success', DANGER: 'danger', NEUTRAL: 'neutral',
});

const { ACTION, WAITING, OK, CLOSED } = TONES;
const { WARNING, SUCCESS, DANGER, NEUTRAL } = PANEL_TONES;

/**
 * Lo mínimo de una reserva que hace falta para saber su estado (sirve para la clienta y el panel).
 * @typedef {{ status: string, paymentStatus?: string | null, paymentMethod?: string | null, paymentContinuationStatus?: string | null }} BookingLike
 */

// estado: [título, descripción para la clienta, color en el sitio, color en el panel]
/** @type {Record<string, string[]>} */
const STATUSES = {
  PENDING_ADMIN_APPROVAL: ['Pendiente de aprobación administrativa',
    'La administradora debe aprobar la reserva. No se requiere anticipo.', WAITING, WARNING],
  PENDING_PAYMENT: ['Pendiente de comprobante',
    'Presentá el comprobante antes de que venza la retención del horario.', ACTION, WARNING],
  PENDING_TRANSFER_VALIDATION: ['Transferencia en revisión',
    'Recibimos el comprobante. Leniza confirmará el pago al verificar su cuenta bancaria.', WAITING, WARNING],
  PENDING_CASH_APPROVAL: ['Pendiente de aprobación',
    'La estética debe aprobar el turno. El pago en efectivo se realizará al asistir.', WAITING, WARNING],
  CONFIRMED: ['Turno confirmado', 'Tu reserva está confirmada.', OK, SUCCESS],
  EXPIRED: ['Solicitud vencida',
    'El plazo de retención terminó y el horario ya no está reservado.', CLOSED, NEUTRAL],
  CASH_REJECTED: ['Solicitud rechazada',
    'El horario quedó libre. Podés volver a reservar con otro medio de pago.', CLOSED, DANGER],
  CANCELLED_BY_CLIENT: ['Reserva cancelada', 'Cancelaste esta reserva.', CLOSED, NEUTRAL],
  CANCELLED_BY_BUSINESS: ['Reserva cancelada por la estética', 'La estética canceló esta reserva.', CLOSED, DANGER],
  PENDING_ATTENDANCE_CONFIRMATION: ['Atención por confirmar',
    'El resultado de la atención está pendiente de registro.', WAITING, WARNING],
  ATTENDED: ['Atención realizada', 'La atención se registró como realizada.', OK, NEUTRAL],
  NO_SHOW: ['Inasistencia registrada', 'La atención se registró como inasistencia.', CLOSED, DANGER],
};

// Casos que dependen del pago y no solo del estado de la reserva.
const PAYMENT_REJECTED = ['Pago rechazado', 'Mercado Pago no completó el cobro. El horario quedó libre; '
  + 'elegí otro turno si querés intentar nuevamente.', CLOSED, NEUTRAL];
const PAID_TOO_LATE = ['Pago aprobado, turno no disponible', 'El pago llegó después del vencimiento y el horario '
  + 'ya no estaba libre. La administración revisará cómo resolverlo.', CLOSED, WARNING];
const ONLINE_PAYMENT_PENDING = ['Pago en línea pendiente',
  'La reserva se confirmará cuando Mercado Pago verifique el cobro.', ACTION, WARNING];
const UNKNOWN = ['Estado de la reserva', 'Consultá con la estética por esta reserva.', WAITING, NEUTRAL];

/** @param {BookingLike | null | undefined} booking */
function statusRow(booking) {
  if (booking?.paymentStatus === 'APPROVED' && booking.paymentContinuationStatus === 'PENDING')
    return ['Pago aprobado, turno pendiente',
      'El pago ya está registrado. Estamos completando la confirmación del turno; no vuelvas a pagar.', WAITING, WARNING];
  if (booking?.paymentStatus === 'APPROVED_BUT_BLOCKED') return PAID_TOO_LATE;
  if (booking?.paymentMethod === 'MERCADO_PAGO' && booking.paymentStatus === 'REJECTED' && booking.status === 'PENDING_PAYMENT')
    return ['Pago rechazado, podés reintentar',
      'El intento no fue aprobado. Podés volver a pagar mientras siga vigente el plazo original.', ACTION, WARNING];
  if (booking?.paymentStatus === 'REJECTED') return PAYMENT_REJECTED;
  if (booking?.paymentMethod === 'MERCADO_PAGO' && booking.status === 'PENDING_PAYMENT') return ONLINE_PAYMENT_PENDING;
  if (booking?.status === 'PAYMENT_REJECTED') return PAYMENT_REJECTED;
  return STATUSES[booking?.status ?? ''] || UNKNOWN;
}

/** [título, descripción] del estado, para mostrar a la clienta. */
/** @param {BookingLike | null | undefined} booking */
export function bookingStatusInfo(booking) {
  const [title, description] = statusRow(booking);
  return [title, description];
}

/** Título corto del estado (lo usa el panel en etiquetas y listas). */
/** @param {BookingLike | null | undefined} booking */
export function statusLabel(booking) {
  return statusRow(booking)[0];
}

/** Color del estado en el sitio de clientas. */
/** @param {BookingLike | null | undefined} booking */
export function bookingTone(booking) {
  return statusRow(booking)[2];
}

/** Color del estado en el panel. El texto del estado siempre acompaña al color. */
/** @param {BookingLike | null | undefined} booking */
export function statusTone(booking) {
  return statusRow(booking)[3];
}

const NO_PAYMENT_LABELS = {
  NO_UPFRONT: 'No requiere pago anticipado',
  CASH: 'Se paga en efectivo al asistir',
  BANK_TRANSFER: 'Todavía no registramos tu pago',
  MERCADO_PAGO: 'Todavía no registramos tu pago'
};
const PAYMENT_STATUS_LABELS = {
  PENDING: 'Pendiente',
  PENDING_VALIDATION: 'En revisión',
  PENDING_COLLECTION:'A cobrar en el local',
  APPROVED: 'Aprobado',
  APPROVED_BUT_BLOCKED: 'Aprobado, la estética lo está revisando',
  REJECTED: 'Rechazado',
  REFUNDED: 'Devuelto',
  COMPENSATED: 'Compensado por la estética'
};
/** Situación del pago, separada del estado de la reserva (CU13 pasos 5 y 9, A3, E4). @param {BookingLike} booking */
export function paymentStatusLabel(booking) {
  if (!booking.paymentStatus)
    return NO_PAYMENT_LABELS[booking.paymentMethod] || 'Respaldada con cuponera';
  return PAYMENT_STATUS_LABELS[booking.paymentStatus] || 'Estado del pago no disponible';
}
