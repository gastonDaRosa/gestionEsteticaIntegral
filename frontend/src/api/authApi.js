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
