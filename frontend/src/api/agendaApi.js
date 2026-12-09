import { apiRequest } from './httpClient.js';

export const getAgenda = () => apiRequest('/admin/agenda');
export const saveAgenda = (snapshot) => apiRequest('/admin/agenda', {
  method: 'PUT',
  body: JSON.stringify(snapshot),
});
