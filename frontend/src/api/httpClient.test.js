import { afterEach, expect, it, vi } from 'vitest';
import { apiFetch, apiRequest, SESSION_EXPIRED_EVENT } from './httpClient.js';

const jsonResponse = (status, body) => ({ ok: status < 400, status, json: async () => body });

afterEach(() => localStorage.clear());

it('traduce una falla de red a un mensaje en español', async () => {
  vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')));
  await expect(apiRequest('/services')).rejects.toMatchObject({
    name: 'ApiError', status: 0, code: 'NETWORK_ERROR', message: expect.stringMatching(/conexión/),
  });
});

it('corta el pedido cuando vence el tiempo máximo', async () => {
  vi.stubGlobal('fetch', vi.fn((url, { signal }) => new Promise((resolve, reject) => {
    signal.addEventListener('abort', () => reject(new DOMException('Aborted', 'AbortError')));
  })));
  await expect(apiRequest('/services', { timeoutMs: 10 })).rejects.toMatchObject({
    status: 0, code: 'TIMEOUT', message: expect.stringMatching(/tardando/),
  });
});

it('relanza la cancelación pedida por la pantalla para que la ignore', async () => {
  vi.stubGlobal('fetch', vi.fn((url, { signal }) => new Promise((resolve, reject) => {
    signal.addEventListener('abort', () => reject(new DOMException('Aborted', 'AbortError')));
  })));
  const controller = new AbortController();
  const request = apiRequest('/services', { signal: controller.signal });
  controller.abort();
  await expect(request).rejects.toMatchObject({ name: 'AbortError' });
});

it('usa el detalle del backend y, si no hay, un mensaje según el estado', async () => {
  vi.stubGlobal('fetch', vi.fn()
    .mockResolvedValueOnce(jsonResponse(409, { detail: 'El horario ya no está disponible', code: 'SLOT_TAKEN' }))
    .mockResolvedValueOnce({ ok: false, status: 502, json: async () => { throw new SyntaxError('html'); } })
    .mockResolvedValueOnce(jsonResponse(429, {})));
  await expect(apiRequest('/bookings', { method: 'POST', body: '{}' })).rejects.toMatchObject({
    status: 409, code: 'SLOT_TAKEN', message: 'El horario ya no está disponible',
  });
  await expect(apiRequest('/services')).rejects.toMatchObject({ status: 502, message: expect.stringMatching(/servidor/) });
  await expect(apiRequest('/auth/login')).rejects.toMatchObject({ status: 429, message: expect.stringMatching(/demasiados intentos/) });
});

it('informa una respuesta exitosa que no es JSON', async () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue({
    ok: true, status: 200, json: async () => { throw new SyntaxError('Unexpected token <'); },
  }));
  await expect(apiRequest('/services')).rejects.toMatchObject({ code: 'INVALID_RESPONSE' });
});

it('avisa que la sesión venció solo si se envió un token fuera de /auth', async () => {
  const listener = vi.fn();
  window.addEventListener(SESSION_EXPIRED_EVENT, listener);
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(401, {})));
  await expect(apiRequest('/services')).rejects.toMatchObject({ status: 401 });
  expect(listener).not.toHaveBeenCalled();
  localStorage.setItem('authToken', 'token');
  await expect(apiRequest('/auth/login')).rejects.toMatchObject({ status: 401 });
  expect(listener).not.toHaveBeenCalled();
  await expect(apiRequest('/services')).rejects.toMatchObject({ message: 'Tu sesión venció. Volvé a ingresar.' });
  expect(listener).toHaveBeenCalledTimes(1);
  window.removeEventListener(SESSION_EXPIRED_EVENT, listener);
});

it('envía el token y el tipo de contenido solo cuando corresponde', async () => {
  localStorage.setItem('authToken', 'token');
  const fetchMock = vi.fn().mockResolvedValue({ ok: true, status: 204 });
  vi.stubGlobal('fetch', fetchMock);
  await apiFetch('/services');
  await apiRequest('/services', { method: 'POST', body: '{}' });
  expect(fetchMock.mock.calls[0][1].headers).toEqual({ Authorization: 'Bearer token' });
  expect(fetchMock.mock.calls[1][1].headers).toEqual({
    Authorization: 'Bearer token', 'Content-Type': 'application/json',
  });
});
