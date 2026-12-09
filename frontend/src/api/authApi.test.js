import { expect, it, vi } from 'vitest';
import {
  authenticateWithGoogle,
  loginWithPassword,
  PRIVACY_POLICY_VERSION,
  registerWithPassword,
} from './authApi.js';
import { authResponse, invalidTokenResponse } from '../test/fixtures/auth.js';

it('envía token y consentimiento y devuelve la sesión de la API', async () => {
  const response = authResponse({ newAccount: true });
  const fetchMock = vi
    .fn()
    .mockResolvedValue({ ok: true, status: 201, json: async () => response });
  // Simula solo la red para comprobar el request que construye el cliente real.
  vi.stubGlobal('fetch', fetchMock);

  await expect(authenticateWithGoogle('google-test', true)).resolves.toEqual(response);
  const [url, options] = fetchMock.mock.calls[0];
  expect(url).toBe('/api/v1/auth/google');
  expect(options.method).toBe('POST');
  expect(JSON.parse(options.body)).toEqual({
    idToken: 'google-test',
    consentAccepted: true,
    privacyPolicyVersion: PRIVACY_POLICY_VERSION,
  });
});

it('propaga el rechazo del token con su estado y detalle', async () => {
  const error = invalidTokenResponse();
  // Reproduce un rechazo HTTP sin contactar al backend ni a Google.
  vi.stubGlobal(
    'fetch',
    vi.fn().mockResolvedValue({
      ok: false,
      status: 401,
      json: async () => error,
    })
  );
  await expect(authenticateWithGoogle('invalid-token')).rejects.toMatchObject({
    name: 'ApiError',
    status: 401,
    message: error.detail,
  });
});

it('envía el registro con contraseña con el consentimiento y la versión de la política', async () => {
  const response = authResponse({ newAccount: true });
  const fetchMock = vi
    .fn()
    .mockResolvedValue({ ok: true, status: 201, json: async () => response });
  vi.stubGlobal('fetch', fetchMock);

  const data = {
    firstName: 'Ana',
    lastName: 'Pérez',
    email: 'ana.perez@example.com',
    phone: '099123456',
    password: 'tulipan-rojo-2026',
  };
  await expect(registerWithPassword(data)).resolves.toEqual(response);
  const [url, options] = fetchMock.mock.calls[0];
  expect(url).toBe('/api/v1/auth/register');
  expect(options.method).toBe('POST');
  expect(JSON.parse(options.body)).toEqual({
    ...data,
    consentAccepted: true,
    privacyPolicyVersion: PRIVACY_POLICY_VERSION,
  });
});

it('envía el login con contraseña solo con email y contraseña', async () => {
  const response = authResponse();
  const fetchMock = vi
    .fn()
    .mockResolvedValue({ ok: true, status: 200, json: async () => response });
  vi.stubGlobal('fetch', fetchMock);

  const data = { email: 'ana.perez@example.com', password: 'tulipan-rojo-2026' };
  await expect(loginWithPassword(data)).resolves.toEqual(response);
  const [url, options] = fetchMock.mock.calls[0];
  expect(url).toBe('/api/v1/auth/login');
  expect(options.method).toBe('POST');
  expect(JSON.parse(options.body)).toEqual(data);
});
