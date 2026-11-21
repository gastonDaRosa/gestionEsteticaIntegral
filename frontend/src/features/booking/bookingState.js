// @ts-check
// Cómo se presenta una reserva a la clienta: pasos, qué falta hacer y referencia corta.
// Los textos y colores de cada estado están en bookingStatus.js (compartido con el panel).
import { bookingTone, TONES } from './bookingStatus.js';

export { bookingTone, TONES };

/** @typedef {import('../../api/types.js').MyBooking} MyBooking */

/** La clienta tiene que hacer algo antes de que venza la retención del horario. */
/** @param {MyBooking} booking @param {number} [now] */
export function needsClientAction(booking, now = Date.now()) {
  return booking?.status === 'PENDING_PAYMENT' && bookingTone(booking) === TONES.ACTION
    && !isHoldExpired(booking, now);
}

/** @param {Pick<MyBooking, 'heldUntil'>} booking @param {number} [now] */
export function isHoldExpired(booking, now = Date.now()) {
  const heldUntil = booking?.heldUntil;
  return Boolean(heldUntil) && new Date(/** @type {string} */ (heldUntil)).getTime() <= now;
}

/** Turno que todavía no pasó y sigue vigente (no vencido ni cancelado). */
/** @param {MyBooking} booking @param {number} [now] */
export function isUpcoming(booking, now = Date.now()) {
  return bookingTone(booking) !== TONES.CLOSED && new Date(booking.startsAt).getTime() > now;
}

/** Próximos primero por fecha; anteriores del más reciente al más viejo. */
/** @param {MyBooking[]} bookings @param {number} [now] */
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
/** @param {MyBooking} booking */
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
/** @param {string | null | undefined} bookingId */
export function bookingReference(bookingId) {
  return (bookingId || '').replace(/-/g, '').slice(0, 8).toUpperCase();
}

/** @param {MyBooking[]} bookings @param {string} tone */
export function filterByTone(bookings, tone) {
  if (tone === 'all') return bookings;
  return bookings.filter((booking) => bookingTone(booking) === tone);
}

/** @param {MyBooking[]} bookings */
export function countByTone(bookings) {
  const counts = Object.fromEntries(Object.values(TONES).map((tone) => [tone, 0]));
  for (const booking of bookings) {
    const tone = bookingTone(booking);
    counts[tone]++;
  }
  return counts;
}
