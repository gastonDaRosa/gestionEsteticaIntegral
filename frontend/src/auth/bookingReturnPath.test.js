import { expect, it } from 'vitest';
import { bookingReturnPath } from './bookingReturnPath.js';

it('recupera únicamente la ruta interna de la reserva', () => {
  const selection = '/reservar?professionalServiceId=123&startsAt=2035-06-08T10%3A00';
  expect(bookingReturnPath('?returnTo=' + encodeURIComponent(selection))).toBe(selection);
  expect(bookingReturnPath('?returnTo=' + encodeURIComponent('https://example.com')))
    .toBe('/mi-cuenta');
  expect(bookingReturnPath('?returnTo=' + encodeURIComponent('//example.com')))
    .toBe('/mi-cuenta');
});
