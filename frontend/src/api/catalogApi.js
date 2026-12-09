// @ts-check
import { apiRequest } from './httpClient.js';

/** @typedef {import('./types.js').PublicService} PublicService */

/** @type {(signal?: AbortSignal) => Promise<PublicService[]>} */
export const getPublicServices = (signal) => apiRequest('/catalog/public/services', { signal });
/** @type {(id: string, signal?: AbortSignal) => Promise<PublicService>} */
export const getPublicService = (id, signal) =>
  apiRequest('/catalog/public/services/' + encodeURIComponent(id), { signal });
/** @type {(id: string, signal?: AbortSignal) => Promise<import('./types.js').ProfessionalOption[]>} */
export const getServiceProfessionals = (id, signal) =>
  apiRequest('/catalog/public/services/' + encodeURIComponent(id) + '/professionals', { signal });
/**
 * Horarios libres de un día (fecha AAAA-MM-DD).
 * @type {(id: string, date: string, signal?: AbortSignal) => Promise<import('./types.js').Slot[]>}
 */
export const getServiceAvailability = (id, date, signal) =>
  apiRequest('/catalog/public/services/' + encodeURIComponent(id)
    + '/availability?' + new URLSearchParams({ date }), { signal });
