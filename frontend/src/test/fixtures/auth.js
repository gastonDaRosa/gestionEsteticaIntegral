// Cada llamada devuelve una sesión sintética nueva, adaptable al escenario.
export function authResponse(overrides = {}) {
  return {
    accessToken: 'synthetic-session-token',
    tokenType: 'Bearer',
    expiresInSeconds: 3600,
    newAccount: false,
    ...overrides,
  };
}

// Mantiene el formato de error esperado de la API, sin credenciales reales.
export function invalidTokenResponse() {
  return { status: 401, detail: 'El token de Google no es válido' };
}
