import { apiRequest } from './httpClient.js';

export const listProfessionals = (signal) => apiRequest('/admin/professionals', { signal });
export const listEligibleStaff = (signal) => apiRequest('/admin/professionals/eligible-users', { signal });
export const createProfessional = (data) => apiRequest('/admin/professionals', {
  method: 'POST', body: JSON.stringify(data),
});
export const assignProfessionalService = (professionalId, serviceId, availabilityMode = 'CENTER_HOURS') =>
  apiRequest(`/admin/professionals/${professionalId}/services`, {
    method: 'POST', body: JSON.stringify({ serviceId, availabilityMode }),
  });
export const changeProfessionalServiceMode = (professionalId, offeringId, availabilityMode) =>
  apiRequest(`/admin/professionals/${professionalId}/services/${offeringId}/availability-mode`, {
    method: 'PUT', body: JSON.stringify({ availabilityMode }),
  });
export const removeProfessionalService = (professionalId, offeringId) =>
  apiRequest(`/admin/professionals/${professionalId}/services/${offeringId}`, {
    method: 'DELETE',
  });
export const addServiceWeeklyWindow = (professionalId, offeringId, data) =>
  apiRequest(`/admin/professionals/${professionalId}/services/${offeringId}/weekly-windows`, {
    method: 'POST', body: JSON.stringify(data),
  });
export const updateServiceWeeklyWindow = (professionalId, offeringId, windowId, data) =>
  apiRequest(`/admin/professionals/${professionalId}/services/${offeringId}/weekly-windows/${windowId}`, {
    method: 'PUT', body: JSON.stringify(data),
  });
export const publishServiceWeeklyWindow = (professionalId, offeringId, windowId, published) =>
  apiRequest(`/admin/professionals/${professionalId}/services/${offeringId}/weekly-windows/${windowId}`, {
    method: 'PATCH', body: JSON.stringify({ published }),
  });
export const deleteServiceWeeklyWindow = (professionalId, offeringId, windowId) =>
  apiRequest(`/admin/professionals/${professionalId}/services/${offeringId}/weekly-windows/${windowId}`, {
    method: 'DELETE',
  });
export const addServiceDatedWindow = (professionalId, offeringId, data) =>
  apiRequest(`/admin/professionals/${professionalId}/services/${offeringId}/dated-windows`, {
    method: 'POST', body: JSON.stringify(data),
  });
export const updateServiceDatedWindow = (professionalId, offeringId, windowId, data) =>
  apiRequest(`/admin/professionals/${professionalId}/services/${offeringId}/dated-windows/${windowId}`, {
    method: 'PUT', body: JSON.stringify(data),
  });
export const publishServiceDatedWindow = (professionalId, offeringId, windowId, published) =>
  apiRequest(`/admin/professionals/${professionalId}/services/${offeringId}/dated-windows/${windowId}`, {
    method: 'PATCH', body: JSON.stringify({ published }),
  });
export const deleteServiceDatedWindow = (professionalId, offeringId, windowId) =>
  apiRequest(`/admin/professionals/${professionalId}/services/${offeringId}/dated-windows/${windowId}`, {
    method: 'DELETE',
  });
export const addProfessionalWeeklySlot = (professionalId, data) =>
  apiRequest(`/admin/professionals/${professionalId}/weekly-slots`, {
    method: 'POST', body: JSON.stringify(data),
  });
export const updateProfessionalWeeklySlot = (professionalId, slotId, data) =>
  apiRequest(`/admin/professionals/${professionalId}/weekly-slots/${slotId}`, {
    method: 'PUT', body: JSON.stringify(data),
  });
export const setProfessionalWeeklySlotEnabled = (professionalId, slotId, enabled) =>
  apiRequest(`/admin/professionals/${professionalId}/weekly-slots/${slotId}`, {
    method: 'PATCH', body: JSON.stringify({ enabled }),
  });
export const deleteProfessionalWeeklySlot = (professionalId, slotId) =>
  apiRequest(`/admin/professionals/${professionalId}/weekly-slots/${slotId}`, {
    method: 'DELETE',
  });
