import { expect, it } from 'vitest';
import { bookingCalendarFile, googleCalendarUrl, opensCalendarFiles } from './calendar.js';

it('genera el evento con la hora de Uruguay y escapa los textos', () => {
  const file = bookingCalendarFile({ bookingId: 'b1', serviceName: 'Limpieza, profunda',
    professionalName: 'Leniza', startsAt: '2026-11-16T10:00:00', endsAt: '2026-11-16T11:00:00' });
  expect(file).toContain('DTSTART;TZID=America/Montevideo:20261116T100000');
  expect(file).toContain('DTEND;TZID=America/Montevideo:20261116T110000');
  expect(file).toContain('SUMMARY:Limpieza\\, profunda');
});

it('arma el link de Google Calendar con la hora de Uruguay', () => {
  const url = new URL(googleCalendarUrl({ serviceName: 'Limpieza facial', professionalName: 'Leniza',
    startsAt: '2026-11-16T10:00:00', endsAt: '2026-11-16T11:00:00' }));
  expect(url.hostname).toBe('calendar.google.com');
  expect(url.searchParams.get('action')).toBe('TEMPLATE');
  expect(url.searchParams.get('text')).toBe('Limpieza facial');
  expect(url.searchParams.get('dates')).toBe('20261116T100000/20261116T110000');
  expect(url.searchParams.get('ctz')).toBe('America/Montevideo');
});

it('solo en iPhone y iPad se usa el archivo .ics como opción principal', () => {
  expect(opensCalendarFiles({ userAgent: 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X)' })).toBe(true);
  expect(opensCalendarFiles({ userAgent: 'Mozilla/5.0', platform: 'MacIntel', maxTouchPoints: 5 })).toBe(true);
  expect(opensCalendarFiles({ userAgent: 'Mozilla/5.0 (Linux; Android 14)', platform: 'Linux' })).toBe(false);
  expect(opensCalendarFiles({ userAgent: 'Mozilla/5.0 (Windows NT 10.0)', platform: 'Win32' })).toBe(false);
});
