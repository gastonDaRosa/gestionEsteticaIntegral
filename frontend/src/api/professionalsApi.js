import { apiRequest } from './httpClient.js';

export const listProfessionals = (signal) => apiRequest('/admin/professionals', { signal });
export const listEligibleStaff = (signal) => apiRequest('/admin/professionals/eligible-users', { signal });
export const createProfessional = (data) => apiRequest('/admin/professionals', {
  method: 'POST', body: JSON.stringify(data),
});
export const assignProfessionalService = (professionalId, serviceId) =>
  apiRequest(`/admin/professionals/${professionalId}/services`, {
    method: 'POST', body: JSON.stringify({ serviceId }),
  });
export const addProfessionalWeeklySlot = (professionalId, data) =>
  apiRequest(`/admin/professionals/${professionalId}/weekly-slots`, {
    method: 'POST', body: JSON.stringify(data),
  });
