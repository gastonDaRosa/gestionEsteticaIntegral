import { addDays, BUSINESS_TIME_ZONE, dateParts } from '../../utils/dates.js';
import { capitalize, statusLabel } from './bookingUtils.js';

export const time = (value) => value?.slice(11, 16);
export const range = (item) => `${time(item.startsAt)} a ${time(item.endsAt)}`;
export const dayKey = (value) => value.slice(0, 10);

const businessClock = new Intl.DateTimeFormat('sv-SE', {
  timeZone: BUSINESS_TIME_ZONE, year: 'numeric', month: '2-digit', day: '2-digit',
  hour: '2-digit', minute: '2-digit', second: '2-digit', hourCycle: 'h23',
});

export function businessDateTime(now = Date.now()) {
  return businessClock.format(now).replace(' ', 'T');
}

export function bookingTiming({ booking, status }, now) {
  if (booking.endsAt && booking.endsAt <= now) {
    return ['CONFIRMED', 'PENDING_ATTENDANCE_CONFIRMATION'].includes(status)
      ? 'Turno pasado · atención por registrar'
      : 'Turno pasado';
  }
  if (status === 'CONFIRMED' && booking.startsAt <= now) return 'Turno en curso';
  return null;
}

export function monday(date) {
  const weekday = new Date(date + 'T12:00:00Z').getUTCDay();
  return addDays(date, -((weekday + 6) % 7));
}

export function dateLabel(date) {
  const { weekdayLong, day, monthLong } = dateParts(date);
  return `${capitalize(weekdayLong)} ${day} de ${monthLong}`;
}

export function statusText({ booking, status, held }) {
  const label = statusLabel({ status, paymentMethod: booking.paymentMethod });
  return held ? `Retención vigente · ${label}` : label;
}
