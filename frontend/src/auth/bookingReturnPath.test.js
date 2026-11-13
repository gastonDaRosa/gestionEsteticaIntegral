import { expect, it } from 'vitest';
import { bookingReturnPath, adminReturnPath } from './bookingReturnPath.js';

it('recupera únicamente la ruta interna de la reserva', () => {
  const selection = '/reservar?professionalServiceId=123&startsAt=2035-06-08T10%3A00';
  const bookingId = '223e4567-e89b-42d3-a456-426614174000';
  const paymentReturn = `/reservas/${bookingId}/pago/retorno/aprobado?status=approved`;
  const details = `/mis-turnos/${bookingId}`;
  expect(bookingReturnPath('?returnTo=' + encodeURIComponent(selection))).toBe(selection);
  expect(bookingReturnPath('?returnTo=' + encodeURIComponent(paymentReturn))).toBe(paymentReturn);
  expect(bookingReturnPath('?returnTo=' + encodeURIComponent(details))).toBe(details);
  expect(bookingReturnPath('?returnTo=' + encodeURIComponent('https://example.com')))
    .toBe('/mi-cuenta');
  expect(bookingReturnPath('?returnTo=' + encodeURIComponent('//example.com')))
    .toBe('/mi-cuenta');
  expect(bookingReturnPath('?returnTo=' + encodeURIComponent(
    '/reservas/no-es-un-uuid/pago/retorno/aprobado'
  ))).toBe('/mi-cuenta');
  expect(bookingReturnPath('?returnTo=' + encodeURIComponent(
    `/reservas/${bookingId}/pago/retorno/inventado`
  ))).toBe('/mi-cuenta');
  expect(bookingReturnPath('?returnTo=' + encodeURIComponent(`${details}#externo`)))
    .toBe('/mi-cuenta');
});

it('acepta únicamente destinos administrativos conocidos para el ingreso del personal', () => {
  expect(adminReturnPath('?returnTo=%2Fadmin%2Fagenda')).toBe('/admin/agenda');
  for (const target of ['https://example.com', '//example.com', '/admin/ingresar', '/admin/../ingresar', '/mi-cuenta', '/admin/desconocido']) {
    expect(adminReturnPath('?returnTo=' + encodeURIComponent(target))).toBe('/admin');
  }
});
