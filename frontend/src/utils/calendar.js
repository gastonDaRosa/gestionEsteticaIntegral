// Archivo .ics para que la clienta agregue el turno a su calendario (Google, Apple, Outlook).
// Las horas del turno son de Uruguay; se escriben con TZID para que el calendario las ubique bien.
import { BUSINESS_TIME_ZONE } from './businessDate.js';

const stamp = (localDateTime) => localDateTime.slice(0, 19).replace(/[-:]/g, '');
const escapeText = (text) => String(text || '').replace(/([,;\\])/g, '\\$1').replace(/\n/g, '\\n');

export function bookingCalendarFile(booking, { location = 'Estética & Salud' } = {}) {
  const lines = [
    'BEGIN:VCALENDAR', 'VERSION:2.0', 'PRODID:-//Estetica y Salud//Reservas//ES', 'BEGIN:VEVENT',
    `UID:${booking.bookingId}@estetica-salud`,
    `DTSTAMP:${new Date().toISOString().replace(/[-:]/g, '').slice(0, 15)}Z`,
    `DTSTART;TZID=${BUSINESS_TIME_ZONE}:${stamp(booking.startsAt)}`,
    `DTEND;TZID=${BUSINESS_TIME_ZONE}:${stamp(booking.endsAt || booking.startsAt)}`,
    `SUMMARY:${escapeText(booking.serviceName)}`,
    `DESCRIPTION:${escapeText('Turno con ' + booking.professionalName)}`,
    `LOCATION:${escapeText(location)}`,
    'END:VEVENT', 'END:VCALENDAR',
  ];
  return lines.join('\r\n');
}

/** Descarga el .ics. Devuelve false si el navegador no permite crear el archivo. */
export function downloadBookingCalendar(booking) {
  if (typeof URL.createObjectURL !== 'function') return false;
  const url = URL.createObjectURL(new Blob([bookingCalendarFile(booking)], { type: 'text/calendar' }));
  const link = document.createElement('a');
  link.href = url;
  link.download = 'turno-estetica-salud.ics';
  document.body.append(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
  return true;
}
