// @ts-check
import { apiFetch, apiRequest } from './httpClient.js';

export const PRIVACY_POLICY_VERSION = '1.0';

export function authenticateWithGoogle(idToken, consentAccepted = false) {
  return apiRequest('/auth/google', {
    method: 'POST',
    body: JSON.stringify({
      idToken,
      ...(consentAccepted
        ? { consentAccepted: true, privacyPolicyVersion: PRIVACY_POLICY_VERSION }
        : {}),
    }),
  });
}

export function registerWithPassword({ firstName, lastName, email, phone, password }) {
  return apiRequest('/auth/register', {
    method: 'POST',
    body: JSON.stringify({
      firstName,
      lastName,
      email,
      phone,
      password,
      consentAccepted: true,
      privacyPolicyVersion: PRIVACY_POLICY_VERSION,
    }),
  });
}

export function loginWithPassword({ email, password }) {
  return apiRequest('/auth/login', {
    method: 'POST',
    body: JSON.stringify({ email, password }),
  });
}

/**
 * CU07: pide el enlace de recuperación. El backend responde 202 sin cuerpo exista o no la
 * cuenta (por eso apiFetch y no apiRequest, que esperaría un JSON).
 * @param {string} email
 * @returns {Promise<void>}
 */
export async function requestPasswordRecovery(email) {
  await apiFetch('/auth/password-recovery', {
    method: 'POST',
    body: JSON.stringify({ email }),
  });
}

/**
 * CU07: cambia la contraseña con el token del enlace (un solo uso, vence en 1 hora).
 * @param {string} token
 * @param {string} password
 * @returns {Promise<void>}
 */
export async function confirmPasswordRecovery(token, password) {
  await apiFetch('/auth/password-recovery/confirm', {
    method: 'POST',
    body: JSON.stringify({ token, password }),
  });
}

/**
 * Confirma el correo con el token del enlace (un solo uso, vence en 24 horas).
 * @param {string} token
 * @returns {Promise<void>}
 */
export async function confirmEmailVerification(token) {
  await apiFetch('/auth/email-verification/confirm', {
    method: 'POST',
    body: JSON.stringify({ token }),
  });
}
