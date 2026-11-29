import { expect, it } from 'vitest';
import { dayRangeLabel, formatDateTime, formatTime } from './dates.js';

it('muestra las horas en formato 24 h', () => {
  expect(formatTime('2035-06-08T15:05:00')).toBe('15:05');
  expect(formatDateTime('2035-06-08T15:05:00')).toContain('15:05');
  expect(formatDateTime('2035-06-08T09:00:00', 'short')).toContain('09:00');
  expect(formatDateTime('2035-06-08T15:05:00', 'full')).not.toMatch(/p\. ?m\.|PM/i);
});

it('muestra días y rangos de forma corta, con año solo cuando hace falta', () => {
  expect(dayRangeLabel('2026-12-24', '2026-12-24', '2026-11-28')).toBe('jue 24 dic');
  expect(dayRangeLabel('2026-12-24', '2026-12-26', '2026-11-28')).toBe('24 al 26 dic');
  expect(dayRangeLabel('2026-11-30', '2026-12-02', '2026-11-28')).toBe('30 nov al 2 dic');
  expect(dayRangeLabel('2026-12-28', '2027-01-02', '2026-11-28')).toBe('28 dic 2026 al 2 ene 2027');
  expect(dayRangeLabel('2027-03-01', '2027-03-03', '2026-11-28')).toBe('1 al 3 mar 2027');
});
