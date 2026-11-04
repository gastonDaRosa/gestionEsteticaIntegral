import { apiRequest } from './httpClient.js';

export const getPublicServices = (signal) => apiRequest('/catalog/public/services', { signal });
export const getPublicService = (id, signal) =>
  apiRequest('/catalog/public/services/' + encodeURIComponent(id), { signal });
export const getServiceProfessionals = (id, signal) =>
  apiRequest('/catalog/public/services/' + encodeURIComponent(id) + '/professionals', { signal });
export const getServiceAvailability = (id, date, signal) =>
  apiRequest('/catalog/public/services/' + encodeURIComponent(id)
    + '/availability?' + new URLSearchParams({ date }), { signal });
