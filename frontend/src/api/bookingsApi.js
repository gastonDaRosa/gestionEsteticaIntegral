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
