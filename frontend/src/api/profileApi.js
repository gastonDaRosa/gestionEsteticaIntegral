// @ts-check
import { apiRequest } from './httpClient.js';

// Perfil del usuario del token: GET /api/v1/users/me
export function getProfile() {
  return apiRequest('/users/me');
}
