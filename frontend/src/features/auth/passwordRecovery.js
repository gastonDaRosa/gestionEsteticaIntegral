// @ts-check
// Reglas de la recuperación de acceso (CU07). Las mismas que el backend (PasswordResetRequest):
// el servidor vuelve a validar todo.

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** @param {string} email */
export function isValidEmail(email) {
  return EMAIL_PATTERN.test(email.trim());
}

/**
 * Lee el token del fragmento del enlace (`#token=...`). Va en el fragmento y no en la query
 * para que no viaje al servidor ni quede en los registros de acceso.
 * @param {string} hash
 */
export function tokenFromHash(hash) {
  return new URLSearchParams(hash.replace(/^#/, '')).get('token') || '';
}

/**
 * @param {{ password: string, confirmPassword: string }} form
 * @returns {Record<string, string>}
 */
export function validateNewPassword(form) {
  /** @type {Record<string, string>} */
  const errors = {};
  if (form.password.length < 8 || form.password.length > 72) {
    errors.password = 'La contraseña debe tener entre 8 y 72 caracteres.';
  }
  if (form.confirmPassword !== form.password) {
    errors.confirmPassword = 'Las contraseñas no coinciden.';
  }
  return errors;
}

/** Errores del enlace: vencido, ya usado o inventado. Se resuelven pidiendo uno nuevo. */
export const INVALID_LINK_CODE = 'INVALID_RECOVERY_TOKEN';

/**
 * Traduce el error de la API a mensajes por campo o del formulario.
 * @param {{ status?: number, code?: string, message?: string, body?: any }} requestError
 * @returns {Record<string, string>}
 */
export function resetErrorsFromApi(requestError) {
  if (requestError.code === 'PASSWORD_CONTAINS_EMAIL') {
    return { password: 'La contraseña no puede contener tu email. Elegí otra.' };
  }
  if (requestError.status === 400 && requestError.body?.errors?.password) {
    return { password: requestError.body.errors.password };
  }
  return { form: requestError.message || 'No pudimos cambiar la contraseña. Probá de nuevo.' };
}
