// Cómo se presenta el estado de una reserva a la clienta: color, pasos y qué falta hacer.
// Los textos de cada estado siguen en components/bookingStatusInfo.js (compartido con el panel).

/** Familias visuales de estado. */
export const TONES = Object.freeze({
  ACTION: 'action', // falta algo de la clienta (pagar, subir comprobante)
  WAITING: 'waiting', // espera a la estética
  OK: 'ok', // confirmado o realizado
  CLOSED: 'closed', // vencido, cancelado, rechazado o inasistencia
});

const CLOSED_STATUSES = new Set([
  'EXPIRED', 'CANCELLED_BY_CLIENT', 'CANCELLED_BY_BUSINESS', 'NO_SHOW',
]);
const WAITING_STATUSES = new Set([
  'PENDING_ADMIN_APPROVAL', 'PENDING_TRANSFER_VALIDATION', 'PENDING_CASH_APPROVAL',
  'PENDING_ATTENDANCE_CONFIRMATION',
]);

export function bookingTone(booking) {
  if (booking?.paymentStatus === 'REJECTED' || booking?.paymentStatus === 'APPROVED_BUT_BLOCKED') {
    return TONES.CLOSED;
  }
  if (booking?.status === 'PENDING_PAYMENT') return TONES.ACTION;
  if (WAITING_STATUSES.has(booking?.status)) return TONES.WAITING;
  if (CLOSED_STATUSES.has(booking?.status)) return TONES.CLOSED;
  return TONES.OK;
}

/** La clienta tiene que hacer algo antes de que venza la retención del horario. */
export function needsClientAction(booking, now = Date.now()) {
  return booking?.status === 'PENDING_PAYMENT' && bookingTone(booking) === TONES.ACTION
    && !isHoldExpired(booking, now);
}

export function isHoldExpired(booking, now = Date.now()) {
  return Boolean(booking?.heldUntil) && new Date(booking.heldUntil).getTime() <= now;
}

/** Turno que todavía no pasó y sigue vigente (no vencido ni cancelado). */
export function isUpcoming(booking, now = Date.now()) {
  return bookingTone(booking) !== TONES.CLOSED && new Date(booking.startsAt).getTime() > now;
}

/** Próximos primero por fecha; anteriores del más reciente al más viejo. */
export function splitBookings(bookings, now = Date.now()) {
  const byStart = (a, b) => a.startsAt.localeCompare(b.startsAt);
  const upcoming = bookings.filter((booking) => isUpcoming(booking, now)).sort(byStart);
  const past = bookings.filter((booking) => !isUpcoming(booking, now)).sort((a, b) => byStart(b, a));
  return { upcoming, past };
}

/**
 * Pasos de la reserva para la barra de progreso.
 * Devuelve [{ label, state: 'done' | 'current' | 'todo' }] o null si la reserva ya terminó mal.
 */
export function bookingSteps(booking) {
  if (bookingTone(booking) === TONES.CLOSED) return null;
  const middle = booking.paymentMethod === 'MERCADO_PAGO' || booking.paymentMethod === 'BANK_TRANSFER'
    ? 'Pago' : 'Aprobación';
  const status = booking.status;
  const current = status === 'CONFIRMED' || status === 'PENDING_ATTENDANCE_CONFIRMATION'
    || status === 'ATTENDED' ? 2 : 1;
  return ['Solicitado', middle, 'Confirmado'].map((label, index) => ({
    label,
    state: index < current || (index === 2 && current === 2) ? 'done'
      : index === current ? 'current' : 'todo',
  }));
}

/** Código corto para hablar de la reserva con la estética, en lugar del UUID completo. */
export function bookingReference(bookingId) {
  return (bookingId || '').replace(/-/g, '').slice(0, 8).toUpperCase();
}
