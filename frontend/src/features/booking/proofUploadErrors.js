// @ts-check

/** El archivo no sirve: se puede elegir otro y volver a enviar. */
const FILE_CODES = new Set([
  'INVALID_PROOF', 'PROOF_UNREADABLE', 'PROOF_PASSWORD_PROTECTED', 'PROOF_RESOLUTION_TOO_HIGH',
  'PROOF_TOO_COMPLEX', 'FILE_TOO_LARGE',
]);

/** La reserva ya no admite un comprobante: hay que mirar su estado actual, no reintentar. */
const STATE_CODES = new Set([
  'TRANSFER_HOLD_EXPIRED', 'TRANSFER_PROOF_NOT_ALLOWED', 'TRANSFER_PROOF_EXISTS', 'TRANSFER_NOT_REQUIRED',
]);

/**
 * @typedef {{ kind: 'file' | 'state' | 'unknown' | 'server', message: string }} UploadFailure
 * - file: el archivo fue rechazado; puede elegir otro.
 * - state: la reserva cambió (venció, ya tiene comprobante); se recarga para mostrar su estado.
 * - unknown: se cortó la conexión o se agotó el tiempo; el comprobante pudo haber llegado,
 *   así que primero hay que actualizar el estado antes de volver a enviarlo.
 * - server: el servidor no pudo guardarlo; se puede reintentar.
 */

/**
 * Clasifica el error al subir un comprobante para decidir qué ofrecerle a la clienta.
 * @param {{ status?: number, code?: string, message?: string } | null | undefined} cause
 * @returns {UploadFailure}
 */
export function classifyUploadError(cause) {
  const status = cause?.status;
  const code = cause?.code;
  if ((code && FILE_CODES.has(code)) || status === 413) {
    return { kind: 'file', message: cause?.message || 'El archivo no es válido. Elegí otro y volvé a enviarlo.' };
  }
  if ((code && STATE_CODES.has(code)) || status === 404) {
    return { kind: 'state', message: cause?.message || 'La reserva ya no admite un comprobante.' };
  }
  if (status === 0) {
    return {
      kind: 'unknown',
      message: 'No pudimos confirmar si tu comprobante llegó. Actualizá el estado antes de volver a enviarlo.',
    };
  }
  if (typeof status === 'number' && status >= 500) {
    return { kind: 'server', message: 'No pudimos guardar el comprobante. Intentá nuevamente en unos minutos.' };
  }
  return { kind: 'server', message: cause?.message || 'No pudimos recibir el comprobante. Intentá nuevamente.' };
}
