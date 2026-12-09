// @ts-check
import { apiFetch, apiRequest } from './httpClient.js';

// Perfil del usuario del token: GET /api/v1/users/me
export function getProfile() {
  return apiRequest('/users/me');
}

/**
 * Reenvía el enlace para verificar el correo. Responde 202 sin cuerpo, aunque no haga falta
 * enviarlo (ya verificado o pedido hace menos de 1 minuto).
 * @returns {Promise<void>}
 */
export async function resendEmailVerification() {
  await apiFetch('/users/me/email-verification', { method: 'POST' });
}
