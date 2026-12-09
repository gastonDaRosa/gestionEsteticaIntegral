// @ts-check
// Fechas y horas de toda la app, en un solo lugar.
// - Fechas del negocio (AAAA-MM-DD y LocalDateTime sin zona): siempre en hora de Uruguay.
// - Formatos para mostrar: horas en 24 h ("14:30"), como se usa en Uruguay, sin depender
//   de la configuración regional del navegador.

export const BUSINESS_TIME_ZONE = 'America/Montevideo';

/** Fecha ISO (AAAA-MM-DD) de hoy en Montevideo, desplazada `offset` días. */
export function businessDate(offset = 0, now = new Date()) {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: BUSINESS_TIME_ZONE, year: 'numeric', month: '2-digit', day: '2-digit',
  }).formatToParts(now);
  const part = (type) => Number(parts.find((item) => item.type === type)?.value);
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

/**
 * Día o rango de días para leer de un vistazo: "jue 24 dic", "24 al 26 dic",
 * "28 dic al 2 ene". El año se agrega solo si no es el actual o si el rango lo cruza.
 */
export function dayRangeLabel(startDate, endDate = startDate, today = businessDate()) {
  const start = dateParts(startDate);
  const end = dateParts(endDate || startDate);
  const startYear = startDate.slice(0, 4);
  const endYear = (endDate || startDate).slice(0, 4);
  const thisYear = today.slice(0, 4);
  const withYear = startYear !== endYear || startYear !== thisYear;
  const year = (value) => (withYear ? ` ${value}` : '');
  if (!endDate || endDate === startDate) return `${start.weekday} ${start.day} ${start.month}${year(startYear)}`;
  if (startYear === endYear && start.month === end.month) return `${start.day} al ${end.day} ${end.month}${year(endYear)}`;
  if (startYear === endYear) return `${start.day} ${start.month} al ${end.day} ${end.month}${year(endYear)}`;
  return `${start.day} ${start.month}${year(startYear)} al ${end.day} ${end.month}${year(endYear)}`;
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

// Formatos para mostrar valores que llegan del backend.
const LOCALE = 'es-UY';
/** @type {Intl.DateTimeFormatOptions} */
const H24 = { hourCycle: 'h23' };

const time = new Intl.DateTimeFormat(LOCALE, { hour: '2-digit', minute: '2-digit', ...H24 });
const dateTimeFormats = {
  full: new Intl.DateTimeFormat(LOCALE, { dateStyle: 'full', timeStyle: 'short', ...H24 }),
  long: new Intl.DateTimeFormat(LOCALE, { dateStyle: 'long', timeStyle: 'short', ...H24 }),
  short: new Intl.DateTimeFormat(LOCALE, { dateStyle: 'short', timeStyle: 'short', ...H24 }),
};

/** Hora en 24 h, por ejemplo "09:00". */
export const formatTime = (value) => time.format(new Date(value));

/** Fecha y hora en 24 h. style: 'full' | 'long' | 'short'. */
export function formatDateTime(value, style = 'long') {
  return dateTimeFormats[style].format(new Date(value));
}

const longDate = new Intl.DateTimeFormat(LOCALE, { weekday: 'long', day: 'numeric', month: 'long' });
const shortDate = new Intl.DateTimeFormat(LOCALE, { weekday: 'short', day: 'numeric', month: 'numeric' });

/** "lunes, 16 de noviembre". */
export const formatLongDate = (value) => longDate.format(new Date(value));
/** "lun, 16/11". */
export const formatShortDate = (value) => shortDate.format(new Date(value));
