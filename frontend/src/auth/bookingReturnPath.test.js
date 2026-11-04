import { expect, it } from 'vitest';
import { bookingReturnPath, adminReturnPath } from './bookingReturnPath.js';

it('recupera únicamente la ruta interna de la reserva', () => {
  const selection = '/reservar?professionalServiceId=123&startsAt=2035-06-08T10%3A00';
  expect(bookingReturnPath('?returnTo=' + encodeURIComponent(selection))).toBe(selection);
  expect(bookingReturnPath('?returnTo=' + encodeURIComponent('https://example.com')))
    .toBe('/mi-cuenta');
  expect(bookingReturnPath('?returnTo=' + encodeURIComponent('//example.com')))
    .toBe('/mi-cuenta');
});

it('acepta únicamente destinos administrativos conocidos para el ingreso del personal', () => {
  expect(adminReturnPath('?returnTo=%2Fadmin%2Fagenda')).toBe('/admin/agenda');
  for (const target of ['https://example.com', '//example.com', '/admin/ingresar', '/admin/../ingresar', '/mi-cuenta', '/admin/desconocido']) {
    expect(adminReturnPath('?returnTo=' + encodeURIComponent(target))).toBe('/admin');
  }
});
