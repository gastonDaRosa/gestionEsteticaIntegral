import { apiRequest } from './httpClient.js';

// Reutiliza el cliente que adjunta el token y traduce los errores de la API.
export const listServices = (signal) => apiRequest('/admin/services', { signal });
export const createService = (data) =>
  apiRequest('/admin/services', {
    method: 'POST',
    body: JSON.stringify(data),
  });
export const updateService = (id, data) =>
  apiRequest(`/admin/services/${id}`, {
    method: 'PUT',
    body: JSON.stringify(data),
  });

export const publishService = (id) =>
  apiRequest(`/admin/services/${id}/publish`, { method: 'POST' });
export const deactivateService = (id) =>
  apiRequest(`/admin/services/${id}/deactivate`, { method: 'POST' });

// Fotos del servicio (hasta 5; la primera es la portada). Los cambios se guardan al instante.
export function uploadServiceImage(id, file) {
  const body = new FormData();
  body.append('file', file);
  return apiRequest(`/admin/services/${id}/images`, { method: 'POST', body });
}
export const reorderServiceImages = (id, imageIds) =>
  apiRequest(`/admin/services/${id}/images/order`, { method: 'PUT', body: JSON.stringify({ imageIds }) });
export const deleteServiceImage = (id, imageId) =>
  apiRequest(`/admin/services/${id}/images/${imageId}`, { method: 'DELETE' });
