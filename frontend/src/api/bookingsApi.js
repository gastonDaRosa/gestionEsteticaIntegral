import { apiRequest } from './httpClient.js';

export function getBookingPreview(professionalServiceId, startsAt, signal) {
  const query = new URLSearchParams({ professionalServiceId, startsAt });
  return apiRequest('/bookings/preview?' + query, { signal });
}

export function requestBooking(selection, paymentMethod, requestKey) {
  return apiRequest('/bookings', {
    method: 'POST',
    headers: { 'Idempotency-Key': requestKey },
    body: JSON.stringify({
      professionalServiceId: selection.professionalServiceId,
      startsAt: selection.startsAt,
      paymentMethod,
    }),
  });
}

export function startMercadoPagoCheckout(bookingId) {
  return apiRequest('/bookings/' + encodeURIComponent(bookingId) + '/mercado-pago/checkout', {
    method: 'POST',
  });
}

export function getLatePaymentIncidents(signal) {
  return apiRequest('/admin/payment-incidents', { signal });
}

export function getMyBookings(signal) {
  return apiRequest('/bookings/mine', { signal });
}

export function getMyBooking(bookingId, signal) {
  return apiRequest('/bookings/' + encodeURIComponent(bookingId), { signal });
}

export function getPendingStaffBookings(professionalId, signal) {
  const query = professionalId ? '?professionalId=' + encodeURIComponent(professionalId) : '';
  return apiRequest('/staff/bookings/pending' + query, { signal });
}

export function getStaffBookings(professionalId, signal) {
  const query = professionalId ? '?professionalId=' + encodeURIComponent(professionalId) : '';
  return apiRequest('/staff/bookings' + query, { signal });
}

export function approveCashBooking(bookingId) {
  return apiRequest('/staff/bookings/' + encodeURIComponent(bookingId) + '/approve-cash', {
    method: 'POST',
  });
}

export function getBankTransferSettings(signal) {
  return apiRequest('/bank-transfer-settings', { signal });
}

export function saveBankTransferSettings(details) {
  return apiRequest('/bank-transfer-settings', { method: 'PUT', body: JSON.stringify(details) });
}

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

export function approveTransfer(proofId) {
  return apiRequest('/admin/transfers/' + encodeURIComponent(proofId) + '/approve', { method: 'POST' });
}

export function rejectTransfer(proofId, reason) {
  return apiRequest('/admin/transfers/' + encodeURIComponent(proofId) + '/reject', {
    method: 'POST', body: JSON.stringify({ reason }),
  });
}

export async function downloadTransferProof(proofId) {
  const baseUrl = import.meta.env.VITE_API_BASE_URL || '/api/v1';
  const token = localStorage.getItem('authToken');
  const response = await fetch(baseUrl + '/admin/transfers/' + encodeURIComponent(proofId) + '/file', {
    headers: { Authorization: `Bearer ${token}` },
  });
  if (!response.ok) throw new Error('No pudimos descargar el comprobante.');
  const blob = await response.blob();
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = 'comprobante-' + proofId + (blob.type === 'application/pdf' ? '.pdf'
    : blob.type === 'image/png' ? '.png' : blob.type === 'image/webp' ? '.webp' : '.jpg');
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 30000);
}
