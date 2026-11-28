import { addDays, dateParts } from '../../utils/dates.js';
import { capitalize, statusLabel } from './bookingUtils.js';

export const time = (value) => value?.slice(11, 16);
export const range = (item) => `${time(item.startsAt)} a ${time(item.endsAt)}`;
export const dayKey = (value) => value.slice(0, 10);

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
