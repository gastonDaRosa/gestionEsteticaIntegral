import { expect, it } from 'vitest';
import { bookingCalendarFile } from './calendar.js';

it('genera el evento con la hora de Uruguay y escapa los textos', () => {
  const file = bookingCalendarFile({ bookingId: 'b1', serviceName: 'Limpieza, profunda',
    professionalName: 'Leniza', startsAt: '2026-11-16T10:00:00', endsAt: '2026-11-16T11:00:00' });
  expect(file).toContain('DTSTART;TZID=America/Montevideo:20261116T100000');
  expect(file).toContain('DTEND;TZID=America/Montevideo:20261116T110000');
  expect(file).toContain('SUMMARY:Limpieza\\, profunda');
});
