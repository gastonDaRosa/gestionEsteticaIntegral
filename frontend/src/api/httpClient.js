// @ts-check
const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api/v1';

/**
 * URL absoluta de un archivo que sirve la API (por ejemplo, la foto de un servicio).
 * La API devuelve rutas que empiezan con /api/v1; se resuelven contra el mismo servidor de la API.
 * @param {string} path
 */
export function apiAssetUrl(path) {
  if (!path) return '';
  const origin = typeof window === 'undefined' ? 'http://localhost' : window.location.origin;
  return new URL(path, new URL(API_BASE_URL, origin)).toString();
}

// Tiempo máximo de espera por pedido. Pasado este plazo se informa al usuario
// en lugar de dejar la pantalla cargando indefinidamente.
export const REQUEST_TIMEOUT_MS = 20000;

// Evento que se emite cuando la API rechaza un token enviado (sesión vencida o
// revocada). AuthContext lo escucha y cierra la sesión en un único lugar.
export const SESSION_EXPIRED_EVENT = 'auth:session-expired';

export class ApiError extends Error {
  /**
   * @param {string} message mensaje en español para mostrar
   * @param {number} status código HTTP (0 sin conexión o tiempo agotado)
   * @param {string} [code] código de error del backend (ProblemDetail "code")
   * @param {unknown} [body] cuerpo completo de la respuesta
   */
  constructor(message, status, code, body) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.body = body;
  }
}

// Mensajes en español para cuando el backend no envía un detalle propio.
/** @param {number} status */
function defaultMessage(status) {
  if (status === 400) return 'Revisá los datos ingresados.';
  if (status === 401) return 'Tu sesión venció. Volvé a ingresar.';
  if (status === 403) return 'No tenés permisos para realizar esta acción.';
  if (status === 404) return 'No encontramos lo que buscabas.';
  if (status === 409) return 'La operación entra en conflicto con datos actuales. Actualizá e intentá de nuevo.';
  if (status === 413) return 'El archivo es demasiado grande.';
  if (status === 429) return 'Hiciste demasiados intentos. Esperá unos minutos y volvé a probar.';
  if (status >= 500) return 'Tuvimos un problema en el servidor. Intentá de nuevo en unos minutos.';
  return 'No pudimos completar la operación. Intentá de nuevo.';
}

/**
 * Une la señal de cancelación de quien llama con el tiempo máximo de espera.
 * Devuelve la señal combinada, una función para saber si venció el plazo y otra para limpiar.
 * @param {AbortSignal | null | undefined} callerSignal
 * @param {number} timeoutMs
 */
function withTimeout(callerSignal, timeoutMs) {
  const controller = new AbortController();
  let timedOut = false;
  const timer = setTimeout(() => {
    timedOut = true;
    controller.abort();
  }, timeoutMs);
  const forwardAbort = () => controller.abort(callerSignal?.reason);
  if (callerSignal?.aborted) controller.abort(callerSignal.reason);
  else callerSignal?.addEventListener('abort', forwardAbort, { once: true });
  return {
    signal: controller.signal,
    hasTimedOut: () => timedOut,
    cleanup: () => {
      clearTimeout(timer);
      callerSignal?.removeEventListener('abort', forwardAbort);
    },
  };
}

/**
 * Hace el pedido y traduce cualquier falla a ApiError con un mensaje en español:
 * sin conexión (status 0), tiempo agotado (status 0, code TIMEOUT) o respuesta HTTP con error.
 * Si quien llama cancela el pedido, se relanza el AbortError original para que lo ignore.
 * @param {string} endpoint ruta relativa a /api/v1
 * @param {RequestInit & { timeoutMs?: number }} [options]
 * @returns {Promise<Response>}
 */
export async function apiFetch(endpoint, options = {}) {
  const { timeoutMs = REQUEST_TIMEOUT_MS, signal: callerSignal, ...fetchOptions } = options;
  const token = localStorage.getItem('authToken');
  /** @type {Record<string, string>} */
  const headers = {
    ...(fetchOptions.body === undefined || fetchOptions.body instanceof FormData
      ? {} : { 'Content-Type': 'application/json' }),
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    .../** @type {Record<string, string>} */ (fetchOptions.headers),
  };
  const timeout = withTimeout(callerSignal, timeoutMs);

  let response;
  try {
    response = await fetch(`${API_BASE_URL}${endpoint}`, {
      ...fetchOptions,
      headers,
      signal: timeout.signal,
    });
  } catch (cause) {
    if (timeout.hasTimedOut()) {
      throw new ApiError('El servidor está tardando demasiado en responder. Intentá de nuevo.', 0, 'TIMEOUT');
    }
    if (callerSignal?.aborted) throw cause;
    throw new ApiError('No pudimos conectarnos. Revisá tu conexión a internet e intentá de nuevo.', 0, 'NETWORK_ERROR');
  } finally {
    timeout.cleanup();
  }

  if (!response.ok) {
    const errorBody = await response.json().catch(() => ({}));
    // Un 401 de /auth/* son credenciales incorrectas, no una sesión vencida.
    if (response.status === 401 && token && !endpoint.startsWith('/auth/')) {
      window.dispatchEvent(new CustomEvent(SESSION_EXPIRED_EVENT));
    }
    throw new ApiError(
      errorBody.detail || errorBody.message || defaultMessage(response.status),
      response.status,
      errorBody.code,
      errorBody
    );
  }
  return response;
}

/**
 * Cliente HTTP centralizado para comunicarse con la API REST de Spring Boot.
 * El tipo de la respuesta lo declara cada función de api/ con `@returns`.
 * @param {string} endpoint
 * @param {RequestInit & { timeoutMs?: number }} [options]
 * @returns {Promise<any>}
 */
export async function apiRequest(endpoint, options = {}) {
  const response = await apiFetch(endpoint, options);
  if (response.status === 204) return null;
  try {
    return await response.json();
  } catch {
    throw new ApiError('Recibimos una respuesta inesperada del servidor. Intentá de nuevo.', response.status,
      'INVALID_RESPONSE');
  }
}
