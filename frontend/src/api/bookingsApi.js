// @ts-check
import { apiFetch, apiRequest } from './httpClient.js';

/**
 * @param {string} professionalServiceId
 * @param {string} startsAt
 * @param {AbortSignal} [signal]
 * @returns {Promise<import('./types.js').BookingPreview>}
 */
export function getBookingPreview(professionalServiceId, startsAt, signal) {
  const query = new URLSearchParams({ professionalServiceId, startsAt });
  return apiRequest('/bookings/preview?' + query, { signal });
}

/**
 * Pide la reserva. La clave de idempotencia evita duplicarla si se reintenta.
 * Las dos versiones avisan si la estética cambió las condiciones mientras la clienta elegía.
 * @param {{ professionalServiceId: string, startsAt: string }} selection
 * @param {import('./types.js').PaymentMethod} paymentMethod
 * @param {string} requestKey
 * @param {import('./types.js').PaymentChoice} [paymentChoice]
 * @param {number} [conditionsVersion] versión de las condiciones del servicio
 * @param {number} [settingsVersion] versión de la configuración global de pagos
 * @param {string} [bankAccountId] cuenta elegida, solo para transferencia
 * @returns {Promise<import('./types.js').BookingRequestResult>}
 */
export function requestBooking(selection, paymentMethod, requestKey, paymentChoice, conditionsVersion,
  settingsVersion, bankAccountId) {
  return apiRequest('/bookings', {
    method: 'POST',
    headers: { 'Idempotency-Key': requestKey },
    body: JSON.stringify({
      professionalServiceId: selection.professionalServiceId,
      startsAt: selection.startsAt,
      paymentMethod,
      paymentChoice,
      conditionsVersion,
      settingsVersion,
      bankAccountId,
    }),
  });
}

/**
 * @param {string} bookingId
 * @returns {Promise<import('./types.js').MercadoPagoCheckout>}
 */
export function startMercadoPagoCheckout(bookingId) {
  return apiRequest('/bookings/' + encodeURIComponent(bookingId) + '/mercado-pago/checkout', {
    method: 'POST',
  });
}

/**
 * @param {string} bookingId
 * @param {AbortSignal} [signal]
 * @returns {Promise<import('./types.js').OnlinePaymentHistory>}
 */
export function getOnlinePaymentAttempts(bookingId, signal) {
  return apiRequest('/bookings/' + encodeURIComponent(bookingId) + '/mercado-pago/attempts', { signal });
}

/** @param {AbortSignal} [signal] */
export function getLatePaymentIncidents(signal) {
  return apiRequest('/admin/payment-incidents', { signal });
}

/**
 * @param {AbortSignal} [signal]
 * @returns {Promise<import('./types.js').MyBooking[]>}
 */
export function getMyBookings(signal) {
  return apiRequest('/bookings/mine', { signal });
}

/**
 * @param {string} bookingId
 * @param {AbortSignal} [signal]
 * @returns {Promise<import('./types.js').MyBooking>}
 */
export function getMyBooking(bookingId, signal) {
  return apiRequest('/bookings/' + encodeURIComponent(bookingId), { signal });
}

/**
 * Cancela una reserva propia (CU14). Repetirlo devuelve la misma reserva cancelada sin efectos nuevos.
 * Con menos de 24 horas el servidor responde 422 (CANCELLATION_TOO_LATE); si ya no se puede cancelar, 409.
 * @param {string} bookingId
 * @returns {Promise<import('./types.js').BookingCancellationResult>}
 */
export function cancelMyBooking(bookingId) {
  return apiRequest('/bookings/' + encodeURIComponent(bookingId) + '/cancellation', { method: 'POST' });
}

/**
 * Horarios libres de un día para reprogramar una reserva propia (CU15): mismo tratamiento y profesional,
 * sin contar su propio turno. Si la reserva ya no se puede reprogramar, el servidor responde 409 o 422.
 * @param {string} bookingId
 * @param {string} date AAAA-MM-DD
 * @param {AbortSignal} [signal]
 * @returns {Promise<string[]>} inicios en hora local del negocio
 */
export function getMyRescheduleOptions(bookingId, date, signal) {
  const query = new URLSearchParams({ date });
  return apiRequest('/bookings/' + encodeURIComponent(bookingId) + '/reschedule-options?' + query, { signal });
}

/**
 * Reprograma una reserva propia (CU15). expectedStartsAt es el horario que la clienta tenía a la vista:
 * si cambió mientras elegía, el servidor responde 409 BOOKING_CHANGED en lugar de pisar el cambio.
 * @param {string} bookingId
 * @param {string} expectedStartsAt
 * @param {string} startsAt
 * @returns {Promise<import('./types.js').ClientRescheduleResult>}
 */
export function rescheduleMyBooking(bookingId, expectedStartsAt, startsAt) {
  return apiRequest('/bookings/' + encodeURIComponent(bookingId) + '/reschedule', {
    method: 'POST', body: JSON.stringify({ expectedStartsAt, startsAt }),
  });
}

/**
 * @param {string | null} professionalId
 * @param {AbortSignal} [signal]
 * @returns {Promise<import('./types.js').StaffBooking[]>}
 */
export function getPendingStaffBookings(professionalId, signal) {
  const query = professionalId ? '?professionalId=' + encodeURIComponent(professionalId) : '';
  return apiRequest('/staff/bookings/pending' + query, { signal });
}

/**
 * @param {string | null} professionalId
 * @param {AbortSignal} [signal]
 * @returns {Promise<import('./types.js').StaffBooking[]>}
 */
export function getStaffBookings(professionalId, signal) {
  const query = professionalId ? '?professionalId=' + encodeURIComponent(professionalId) : '';
  return apiRequest('/staff/bookings' + query, { signal });
}

/**
 * @param {{from: string, through: string, professionalId?: string, serviceId?: string, status?: string, history?: boolean}} filters
 * @param {AbortSignal} [signal]
 */
export function getStaffAgenda({ from, through, professionalId, serviceId, status, history }, signal) {
  const query = new URLSearchParams({ from, through });
  if (professionalId) query.set('professionalId', professionalId);
  if (serviceId) query.set('serviceId', serviceId);
  if (status) query.set('status', status);
  if (history) query.set('history', 'true');
  return apiRequest('/staff/bookings/agenda?' + query, { signal });
}

/** @param {string} bookingId @param {AbortSignal} [signal] */
export function getStaffAgendaDetail(bookingId, signal) {
  return apiRequest('/staff/bookings/' + encodeURIComponent(bookingId) + '/agenda-detail', { signal });
}

/**
 * @param {string} bookingId
 * @param {string} reason
 */
export function rejectCashBooking(bookingId, reason) {
  return apiRequest('/staff/bookings/' + encodeURIComponent(bookingId) + '/reject-cash', {
    method: 'POST', body: JSON.stringify({ reason }),
  });
}

/** @param {string} bookingId */
export function approveCashBooking(bookingId) {
  return apiRequest('/staff/bookings/' + encodeURIComponent(bookingId) + '/approve-cash', {
    method: 'POST',
  });
}

/**
 * @param {AbortSignal} [signal]
 * @returns {Promise<import('./types.js').BankTransferSettings>}
 */
export function getBankTransferSettings(signal) {
  return apiRequest('/bank-transfer-settings', { signal });
}

/** @param {Omit<import('./types.js').BankTransferSettings, 'configured'>} details */
export function saveBankTransferSettings(details) {
  return apiRequest('/bank-transfer-settings', { method: 'PUT', body: JSON.stringify(details) });
}

/**
 * @param {string} bookingId
 * @param {File} file
 * @returns {Promise<import('./types.js').TransferProofReceipt>}
 */
export function uploadTransferProof(bookingId, file) {
  const body = new FormData();
  body.append('file', file);
  return apiRequest('/bookings/' + encodeURIComponent(bookingId) + '/transfer-proof', {
    method: 'POST', body,
  });
}

export function getPendingTransfers() {
  return apiRequest('/admin/transfers/pending');
}

/**
 * Historial de comprobantes (solo ADMIN), paginado en el servidor. page empieza en 0.
 * @param {{ reviewStatus?: string, bookingStatus?: string, page?: number, size?: number }} filters
 * @param {AbortSignal} [signal]
 */
export function getTransferProofHistory({ reviewStatus = '', bookingStatus = '', page = 0, size = 20 } = {}, signal) {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (reviewStatus) params.set('reviewStatus', reviewStatus);
  if (bookingStatus) params.set('bookingStatus', bookingStatus);
  return apiRequest('/admin/transfers?' + params.toString(), { signal });
}

/** @param {string} proofId */
export function approveTransfer(proofId) {
  return apiRequest('/admin/transfers/' + encodeURIComponent(proofId) + '/approve', { method: 'POST' });
}

/**
 * Revisión tardía (solo ADMIN): confirma la transferencia de una reserva vencida si el turno sigue libre.
 * @param {string} proofId
 * @returns {Promise<{ proofId: string, bookingId: string, outcome: 'CONFIRMED' | 'ALREADY_CONFIRMED' | 'REFUND_PENDING', bookingStatus: string }>}
 */
export function approveLateTransfer(proofId) {
  return apiRequest('/admin/transfers/' + encodeURIComponent(proofId) + '/late-approval', { method: 'POST' });
}

/**
 * @param {string} proofId
 * @param {string} reason
 */
export function rejectTransfer(proofId, reason) {
  return apiRequest('/admin/transfers/' + encodeURIComponent(proofId) + '/reject', {
    method: 'POST', body: JSON.stringify({ reason }),
  });
}

/**
 * Trae el archivo del comprobante con la sesión actual, para verlo o descargarlo. El backend lo
 * entrega a ADMIN, a la clienta de la reserva y al colaborador de su profesional.
 * Los comprobantes pueden pesar varios MB: se les da más tiempo que al resto de los pedidos.
 * @param {string} proofId
 */
export async function fetchTransferProof(proofId) {
  const response = await apiFetch('/transfer-proofs/' + encodeURIComponent(proofId) + '/file', {
    timeoutMs: 60000,
  });
  return response.blob();
}

/**
 * @param {string} proofId
 * @param {string} type tipo MIME del archivo
 */
export function proofFileName(proofId, type) {
  return 'comprobante-' + proofId + (type === 'application/pdf' ? '.pdf'
    : type === 'image/png' ? '.png' : type === 'image/webp' ? '.webp' : '.jpg');
}

/** @param {string} bookingId */
export const approveWithoutUpfrontBooking = (bookingId) =>
  apiRequest('/staff/bookings/' + encodeURIComponent(bookingId) + '/approve-without-upfront', { method: 'POST' });

/**
 * Configuración global de pagos: medios, plazos y cuentas (solo ADMIN).
 * @param {AbortSignal} [signal]
 * @returns {Promise<import('./types.js').PaymentSettings>}
 */
export const getPaymentSettings = (signal) => apiRequest('/admin/payment-settings', { signal });

/**
 * @param {import('./types.js').PaymentSettings} settings
 * @returns {Promise<import('./types.js').PaymentSettings>}
 */
export const savePaymentSettings = ({ transferEnabled, cashEnabled, mercadoPagoEnabled,
  paymentHoldHours, approvalHoldHours, version, accounts }) => apiRequest('/admin/payment-settings', {
  method: 'PUT',
  body: JSON.stringify({ transferEnabled, cashEnabled, mercadoPagoEnabled,
    paymentHoldHours, approvalHoldHours, version, accounts }),
});

/**
 * @param {string} bookingId
 * @param {string} date
 * @param {AbortSignal} [signal]
 * @returns {Promise<{booking: import('./types.js').StaffBooking, starts: string[]}>}
 */
export function getRescheduleOptions(bookingId, date, signal) {
  const query = new URLSearchParams({ date });
  return apiRequest('/staff/bookings/' + encodeURIComponent(bookingId) + '/reschedule?' + query, { signal });
}

/**
 * @param {string} bookingId
 * @param {string} expectedStartsAt
 * @param {string} startsAt
 * @returns {Promise<{booking: import('./types.js').StaffBooking, noticeQueued: boolean}>}
 */
export function rescheduleStaffBooking(bookingId, expectedStartsAt, startsAt) {
  return apiRequest('/staff/bookings/' + encodeURIComponent(bookingId) + '/reschedule', {
    method: 'POST', body: JSON.stringify({ expectedStartsAt, startsAt }),
  });
}
