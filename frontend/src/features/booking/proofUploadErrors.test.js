import { expect, it } from 'vitest';
import { ApiError } from '../../api/httpClient.js';
import { classifyUploadError } from './proofUploadErrors.js';

it.each([
  ['INVALID_PROOF', 422], ['PROOF_UNREADABLE', 422], ['PROOF_PASSWORD_PROTECTED', 422],
  ['PROOF_RESOLUTION_TOO_HIGH', 422], ['PROOF_TOO_COMPLEX', 422], ['FILE_TOO_LARGE', 413],
])('un archivo rechazado (%s) permite elegir otro con el mensaje del servidor', (code, status) => {
  expect(classifyUploadError(new ApiError('Mensaje del servidor', status, code)))
    .toEqual({ kind: 'file', message: 'Mensaje del servidor' });
});

it.each(['TRANSFER_HOLD_EXPIRED', 'TRANSFER_PROOF_NOT_ALLOWED', 'TRANSFER_PROOF_EXISTS', 'TRANSFER_NOT_REQUIRED'])(
  'si la reserva ya no lo admite (%s) no invita a reintentar', (code) => {
    expect(classifyUploadError(new ApiError('Cambió la reserva', 422, code)).kind).toBe('state');
  });

it('una reserva que no se encuentra se trata como cambio de estado', () => {
  expect(classifyUploadError(new ApiError('Reserva no encontrada', 404)).kind).toBe('state');
});

it('sin conexión o con tiempo agotado no se sabe si llegó: pide actualizar antes de reenviar', () => {
  for (const code of ['NETWORK_ERROR', 'TIMEOUT']) {
    const failure = classifyUploadError(new ApiError('x', 0, code));
    expect(failure.kind).toBe('unknown');
    expect(failure.message).toMatch(/Actualizá el estado antes de volver a enviarlo/);
  }
});

it('un error del servidor se explica sin detalles internos y permite reintentar', () => {
  expect(classifyUploadError(new ApiError('Ocurrió un error inesperado', 500)))
    .toEqual({ kind: 'server', message: 'No pudimos guardar el comprobante. Intentá nuevamente en unos minutos.' });
});
