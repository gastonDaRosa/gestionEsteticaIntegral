// @ts-check
import { apiRequest } from './httpClient.js';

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
