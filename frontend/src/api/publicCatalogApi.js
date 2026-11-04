import { apiRequest } from './httpClient.js';

export const listPublicServices = (signal) => apiRequest('/catalog/public/services', { signal });

export const getPublicService = (id, signal) =>
  apiRequest(`/catalog/public/services/${encodeURIComponent(id)}`, { signal });

export const getPublicProfessionals = (id, signal) =>
  apiRequest(`/catalog/public/services/${encodeURIComponent(id)}/professionals`, { signal });

export const getPublicAvailability = (id, date, signal) =>
  apiRequest(`/catalog/public/services/${encodeURIComponent(id)}/availability?${new URLSearchParams({ date })}`, { signal });
