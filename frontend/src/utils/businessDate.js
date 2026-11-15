// Fechas del negocio: siempre en hora de Uruguay, sin importar la zona del navegador.
export const BUSINESS_TIME_ZONE = 'America/Montevideo';

/** Fecha ISO (AAAA-MM-DD) de hoy en Montevideo, desplazada `offset` días. */
export function businessDate(offset = 0, now = new Date()) {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: BUSINESS_TIME_ZONE, year: 'numeric', month: '2-digit', day: '2-digit',
  }).formatToParts(now);
  const part = (type) => Number(parts.find((item) => item.type === type).value);
  const date = new Date(Date.UTC(part('year'), part('month') - 1, part('day')));
  date.setUTCDate(date.getUTCDate() + offset);
  return date.toISOString().slice(0, 10);
}

/** Suma días a una fecha ISO sin pasar por la zona horaria local. */
export function addDays(isoDate, days) {
  const [year, month, day] = isoDate.split('-').map(Number);
  const date = new Date(Date.UTC(year, month - 1, day + days));
  return date.toISOString().slice(0, 10);
}

/** Partes de una fecha ISO para mostrar: { weekday: 'lun', day: 16, month: 'nov' }. */
export function dateParts(isoDate) {
  const [year, month, day] = isoDate.slice(0, 10).split('-').map(Number);
  const date = new Date(Date.UTC(year, month - 1, day, 12));
  const format = (options) => new Intl.DateTimeFormat('es-UY', { timeZone: 'UTC', ...options })
    .format(date).replace('.', '').toLowerCase();
  return {
    weekday: format({ weekday: 'short' }),
    weekdayLong: format({ weekday: 'long' }),
    day,
    month: format({ month: 'short' }),
    monthLong: format({ month: 'long' }),
  };
}

/** "lun 16 nov · 10:00" a partir de una fecha y hora local del negocio (sin zona). */
export function shortAppointment(localDateTime) {
  const { weekday, day, month } = dateParts(localDateTime);
  return `${weekday} ${day} ${month} · ${localDateTime.slice(11, 16)}`;
}

/** "lunes 16 de noviembre · 10:00". */
export function longAppointment(localDateTime) {
  const { weekdayLong, day, monthLong } = dateParts(localDateTime);
  return `${weekdayLong} ${day} de ${monthLong} · ${localDateTime.slice(11, 16)}`;
}
