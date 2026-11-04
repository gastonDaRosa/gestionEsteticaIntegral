const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api/v1';

export class ApiError extends Error {
  constructor(message, status, code, body) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.body = body;
  }
}

/**
 * Cliente HTTP centralizado para comunicarse con la API REST de Spring Boot.
 */
export async function apiRequest(endpoint, options = {}) {
  const token = localStorage.getItem('authToken');
  const headers = {
    ...(options.body instanceof FormData ? {} : { 'Content-Type': 'application/json' }),
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...options.headers,
  };

  const response = await fetch(`${API_BASE_URL}${endpoint}`, {
    ...options,
    headers,
  });

  if (!response.ok) {
    const errorBody = await response.json().catch(() => ({}));
    throw new ApiError(
      errorBody.detail || errorBody.message || `HTTP Error ${response.status}`,
      response.status,
      errorBody.code,
      errorBody
    );
  }

  return response.status === 204 ? null : response.json();
}
