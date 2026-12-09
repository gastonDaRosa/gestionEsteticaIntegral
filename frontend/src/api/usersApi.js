import { apiRequest } from './httpClient.js';

export const listUsers = (role, page, signal) =>
  apiRequest(`/admin/users?page=${page}${role ? `&role=${role}` : ''}`, { signal });
export const saveUser = (user, id) =>
  apiRequest(`/admin/users${id ? `/${id}` : ''}`, {
    method: id ? 'PUT' : 'POST',
    body: JSON.stringify(user),
  });
export const setUserEnabled = (id, enabled) =>
  apiRequest(`/admin/users/${id}/status`, { method: 'PATCH', body: JSON.stringify({ enabled }) });
export const inviteUser = (id) => apiRequest(`/admin/users/${id}/invitation`, { method: 'POST' });
export const activateAccount = (token, password) =>
  apiRequest('/auth/activate', { method: 'POST', body: JSON.stringify({ token, password }) });
export const requestEmailChange = (id, email) =>
  apiRequest(`/admin/users/${id}/email-change`, {
    method: 'POST',
    body: JSON.stringify({ email }),
  });
export const findClients = (name, signal) =>
  apiRequest(`/admin/users/client-candidates?name=${encodeURIComponent(name)}`, { signal });
