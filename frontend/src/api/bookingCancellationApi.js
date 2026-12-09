// @ts-check
import { apiRequest } from './httpClient.js';

/** @param {string} bookingId */
const cancellationPath = (bookingId) => '/staff/bookings/' + encodeURIComponent(bookingId) + '/cancellation';

/** @param {string} bookingId @param {AbortSignal} [signal] */
export function getCancellationPreview(bookingId, signal) {
  return apiRequest(cancellationPath(bookingId), { signal });
}

/** @param {string} bookingId @param {{ reviewToken: string, reason: string, voucherEffect: string | null }} request */
export function cancelStaffBooking(bookingId, request) {
  return apiRequest(cancellationPath(bookingId), { method: 'POST', body: JSON.stringify(request) });
}

/** @param {AbortSignal} [signal] */
export function getBookingRefunds(signal) {
  return apiRequest('/admin/booking-refunds', { signal });
}

/** @param {string} bookingId @param {string} paymentId @param {string} reference */
export function recordBookingRefund(bookingId, paymentId, reference) {
  return apiRequest('/admin/booking-refunds/' + encodeURIComponent(bookingId) + '/' + encodeURIComponent(paymentId),
    { method: 'POST', body: JSON.stringify({ reference }) });
}
