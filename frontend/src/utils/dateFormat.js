// Formatos de fecha y hora de toda la app. Se centralizan acá para que las horas
// se muestren siempre en 24 h ("14:30"), como se usa en Uruguay, sin depender
// de la configuración regional del navegador.
const LOCALE = 'es-UY';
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
