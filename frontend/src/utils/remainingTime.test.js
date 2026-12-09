import { expect, it } from 'vitest';
import { remainingTime } from './remainingTime.js';

it('expresa el tiempo restante en horas y minutos', () => {
  const now = new Date('2026-11-15T10:00:00').getTime();
  expect(remainingTime('2026-11-15T21:20:00', now)).toBe('11 h 20 min');
  expect(remainingTime('2026-11-15T12:00:00', now)).toBe('2 h');
  expect(remainingTime('2026-11-15T10:45:00', now)).toBe('45 min');
  expect(remainingTime('2026-11-15T10:00:30', now)).toBe('menos de 1 min');
  expect(remainingTime('2026-11-15T09:00:00', now)).toBeNull();
});
