import { apiRequest } from './httpClient.js';

const registration = '/staff/booking-registration';
const clients = '/staff/booking-clients';
const json = (body) => ({ method: 'POST', body: JSON.stringify(body) });

export const searchBookingClients = (query, signal) =>
  apiRequest(clients + '?' + new URLSearchParams({ query }), { signal });
export const createBookingClient = (client) => apiRequest(clients, json(client));
export const listBookingOfferings = (signal) => apiRequest(registration + '/offerings', { signal });
export const listBookingStarts = (offeringId, date, signal) =>
  apiRequest(registration + '/starts?' + new URLSearchParams({ offeringId, date }), { signal });
export const previewStaffBooking = (clientId, offeringId, startsAt) =>
  apiRequest(registration + '/preview?' + new URLSearchParams({ clientId, offeringId, startsAt }));
export const registerStaffBooking = (request) => apiRequest(registration, json(request));
