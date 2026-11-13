import { expect, it } from 'vitest';
import { formatDateTime, formatTime } from './dateFormat.js';

it('muestra las horas en formato 24 h', () => {
  expect(formatTime('2035-06-08T15:05:00')).toBe('15:05');
  expect(formatDateTime('2035-06-08T15:05:00')).toContain('15:05');
  expect(formatDateTime('2035-06-08T09:00:00', 'short')).toContain('09:00');
  expect(formatDateTime('2035-06-08T15:05:00', 'full')).not.toMatch(/p\. ?m\.|PM/i);
});
