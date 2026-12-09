import { expect, it } from 'vitest';
import {
  bookingReturnPath, adminReturnPath, homePathForRole, loginDestination, postLoginPath,
} from './bookingReturnPath.js';

it('el inicio de cada rol: personal al panel, clientas a Mi cuenta', () => {
  expect(homePathForRole('ADMIN')).toBe('/admin');
  expect(homePathForRole('COLLABORATOR')).toBe('/admin');
  expect(homePathForRole('CUSTOMER')).toBe('/mi-cuenta');
  expect(homePathForRole(null)).toBe('/mi-cuenta');
});

it('el destino del panel pedido al ingresar solo se respeta para el personal', () => {
  expect(loginDestination('', 'ADMIN', '/admin/agenda')).toBe('/admin/agenda');
  expect(loginDestination('', 'COLLABORATOR', '/admin/agenda')).toBe('/admin/agenda');
  expect(loginDestination('', 'CUSTOMER', '/admin/agenda')).toBe('/mi-cuenta');
  expect(loginDestination('', null, '/admin')).toBe('/mi-cuenta');
  expect(loginDestination('', 'ADMIN', undefined)).toBe('/admin');
});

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

it('después de ingresar, el personal va al panel salvo que venga de una reserva', () => {
  const selection = '/reservar?professionalServiceId=123&startsAt=2035-06-08T10%3A00';
  expect(postLoginPath('', 'ADMIN')).toBe('/admin');
  expect(postLoginPath('', 'COLLABORATOR')).toBe('/admin');
  expect(postLoginPath('', 'CUSTOMER')).toBe('/mi-cuenta');
  expect(postLoginPath('', null)).toBe('/mi-cuenta');
  expect(postLoginPath('?returnTo=' + encodeURIComponent(selection), 'ADMIN')).toBe(selection);
  expect(postLoginPath('?returnTo=' + encodeURIComponent('https://example.com'), 'ADMIN')).toBe('/admin');
});

it('acepta las pantallas nuevas del panel como destino del ingreso del personal', () => {
  for (const target of ['/admin/pendientes', '/admin/turnos', '/admin/pagos', '/admin/profesionales',
    '/admin/comprobantes']) {
    expect(adminReturnPath('?returnTo=' + encodeURIComponent(target))).toBe(target);
  }
});
