// @ts-check
// Cómo se presenta una reserva a la clienta: pasos, qué falta hacer y referencia corta.
// Los textos y colores de cada estado están en bookingStatus.js (compartido con el panel).
import { bookingTone, paymentStatusLabel, TONES } from './bookingStatus.js';
import { addDays, dateParts } from '../../utils/dates.js';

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

/** Estados que la clienta puede cancelar desde la web (igual que CancellationPolicy en el backend). */
const CLIENT_CANCELLABLE = new Set([
  'PENDING_PAYMENT', 'PENDING_TRANSFER_VALIDATION', 'PENDING_CASH_APPROVAL', 'PENDING_ADMIN_APPROVAL', 'CONFIRMED',
]);

/** Anticipación mínima para cancelar sola (CU14 RN1). Con 24 horas exactas todavía se puede. */
export const MINIMUM_CANCELLATION_NOTICE_MS = 24 * 60 * 60 * 1000;

/** Estados que la clienta puede reprogramar desde la web (igual que ReschedulePolicy en el backend). */
const CLIENT_RESCHEDULABLE = new Set(['CONFIRMED', 'PENDING_TRANSFER_VALIDATION']);

/** Reprogramaciones que la clienta puede hacer sola por turno (CU15, Booking.MAX_CLIENT_RESCHEDULES). */
export const MAX_CLIENT_RESCHEDULES = 1;

/**
 * Qué acciones mostrar en el detalle de la reserva (CU13 paso 10, CU14, CU15).
 * - cancel: la clienta puede cancelar desde la web.
 * - cancelLate: sigue vigente pero faltan menos de 24 horas; se le indica comunicarse con la estética (E2).
 * - reschedule: la puede reprogramar desde la web (confirmada o con el comprobante en revisión).
 * - rescheduleLate: se podría reprogramar, pero faltan menos de 24 horas (CU15 E1).
 * - rescheduleUsed: ya usó su única reprogramación (CU15 E2).
 * Es solo una ayuda visual: el servidor vuelve a validar estado, contador y anticipación.
 * @param {MyBooking} booking @param {number} [now]
 */
export function availableActions(booking, now = Date.now()) {
  const open = CLIENT_CANCELLABLE.has(booking?.status) && !isHoldExpired(booking, now);
  const timeLeft = new Date(booking?.startsAt).getTime() - now;
  const early = timeLeft >= MINIMUM_CANCELLATION_NOTICE_MS;
  const late = timeLeft > 0 && !early;
  const reschedulable = CLIENT_RESCHEDULABLE.has(booking?.status) && !isHoldExpired(booking, now);
  const used = (booking?.clientRescheduleCount ?? 0) >= MAX_CLIENT_RESCHEDULES;
  return {
    cancel: open && early,
    cancelLate: open && late,
    reschedule: reschedulable && early && !used,
    rescheduleLate: reschedulable && late,
    rescheduleUsed: reschedulable && early && used,
  };
}

/**
 * Consecuencias que la clienta ve antes de confirmar la cancelación (CU14 paso 5, A1, A3).
 * Política acordada con la estética: un pago aprobado queda registrado y ella coordina la devolución.
 * @param {MyBooking} booking
 */
export function cancellationConsequences(booking) {
  const notes = ['El horario se libera y otra persona lo puede reservar.',
    'La reserva queda en tu historial como cancelada.'];
  if (booking.paymentStatus === 'APPROVED') {
    notes.push('Lo que pagaste queda registrado. La estética se va a comunicar con vos para coordinar '
      + 'la devolución o dejarlo a favor.');
  } else if (booking.status === 'PENDING_TRANSFER_VALIDATION') {
    notes.push('La estética todavía no revisó tu comprobante. Si ya transferiste, se va a comunicar con vos '
      + 'para coordinar la devolución.');
  } else {
    notes.push('Como no hay un pago aprobado, no queda nada pendiente de devolución.');
  }
  return notes;
}

/**
 * Qué cambia y qué no al reprogramar, para la confirmación (CU15 paso 7).
 * @param {MyBooking} booking
 */
export function rescheduleConsequences(booking) {
  const notes = ['Es la única reprogramación que podés hacer desde la web. Para otro cambio, comunicate con la estética.',
    'Tu horario actual se libera para otra persona.'];
  if (booking.status === 'PENDING_TRANSFER_VALIDATION') {
    notes.push('La estética sigue revisando tu comprobante. El plazo para validarlo no cambia.');
  } else if (booking.paymentStatus === 'APPROVED') {
    notes.push('Lo que ya pagaste sigue asociado a este turno.');
  }
  return notes;
}

/**
 * Hasta cuándo la clienta puede cambiar el turno sola: 24 horas antes del inicio, como fecha y hora.
 * Ejemplo: "lunes 30 de noviembre a las 10:00". En Uruguay no hay cambio de hora, así que alcanza con
 * restar un día a la fecha local del turno.
 * @param {string} startsAt fecha y hora local del negocio (sin zona)
 */
export function changeDeadlineLabel(startsAt) {
  const { weekdayLong, day, monthLong } = dateParts(addDays(startsAt.slice(0, 10), -1));
  return `${weekdayLong} ${day} de ${monthLong} a las ${startsAt.slice(11, 16)}`;
}

const METHOD_PHRASES = {
  BANK_TRANSFER: 'por transferencia', MERCADO_PAGO: 'con Mercado Pago',
};

/**
 * Resumen del pago en frases cortas, en lugar de cuatro filas sueltas (forma de pago, pago, precio, seña):
 * qué pagó, cuánto le queda y dónde. Devuelve una o dos frases.
 * @param {MyBooking} booking
 * @param {(value: number) => string} money formato del importe
 * @returns {string[]}
 */
export function paymentSummary(booking, money) {
  const price = Number(booking.agreedPrice) || 0;
  const upfront = Number(booking.requestedPaymentAmount ?? booking.agreedDeposit) || 0;
  const closed = bookingTone(booking) === TONES.CLOSED;
  const paid = booking.paymentStatus === 'APPROVED' || booking.paymentStatus === 'APPROVED_BUT_BLOCKED';
  const phrase = METHOD_PHRASES[booking.paymentMethod];

  if (booking.paymentMethod === 'CASH') return [`Pagás ${money(price)} en efectivo en el local.`];
  if (booking.paymentMethod === 'NO_UPFRONT') return [`Pagás ${money(price)} en el local, el día del turno.`];
  if (!phrase) return ['Turno con tu cuponera.'];
  const full = upfront >= price;
  if (paid) {
    if (full) return [`Pagaste el total, ${money(upfront)}, ${phrase}.`];
    const paidLine = `Pagaste ${money(upfront)} de seña ${phrase}.`;
    return closed ? [paidLine] : [paidLine, `Te quedan ${money(price - upfront)} para pagar en el local.`];
  }
  if (booking.paymentStatus && booking.paymentStatus !== 'PENDING' && booking.paymentStatus !== 'PENDING_VALIDATION') {
    return [`Precio del turno: ${money(price)}.`, `Pago: ${paymentStatusLabel(booking).toLowerCase()}.`];
  }
  if (closed) return [`Precio del turno: ${money(price)}.`];
  if (full) return [`Para confirmar, pagás el total (${money(upfront)}) ${phrase}.`];
  return [`Para confirmar, pagás ${money(upfront)} de seña ${phrase}.`,
    `El resto (${money(price - upfront)}) lo pagás en el local.`];
}
