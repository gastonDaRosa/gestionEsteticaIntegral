import { describe, expect, it } from 'vitest';
import { isValidEmail, resetErrorsFromApi, tokenFromHash, validateNewPassword } from './passwordRecovery.js';

describe('recuperación de acceso (CU07)', () => {
  it('lee el token del fragmento del enlace', () => {
    expect(tokenFromHash('#token=abc-123_XYZ')).toBe('abc-123_XYZ');
    expect(tokenFromHash('')).toBe('');
    expect(tokenFromHash('#otra=cosa')).toBe('');
  });

  it('acepta emails con espacios alrededor y rechaza los incompletos', () => {
    expect(isValidEmail('  clienta@example.test ')).toBe(true);
    expect(isValidEmail('clienta@')).toBe(false);
  });

  it('pide entre 8 y 72 caracteres y que las dos contraseñas coincidan', () => {
    expect(validateNewPassword({ password: 'corta', confirmPassword: 'corta' })).toHaveProperty('password');
    expect(validateNewPassword({ password: 'x'.repeat(73), confirmPassword: 'x'.repeat(73) }))
      .toHaveProperty('password');
    expect(validateNewPassword({ password: 'Nueva.Clave.2026', confirmPassword: 'Otra.Clave.2026' }))
      .toEqual({ confirmPassword: 'Las contraseñas no coinciden.' });
    expect(validateNewPassword({ password: 'Nueva.Clave.2026', confirmPassword: 'Nueva.Clave.2026' })).toEqual({});
  });

  it('traduce los errores del backend a mensajes por campo', () => {
    expect(resetErrorsFromApi({ status: 422, code: 'PASSWORD_CONTAINS_EMAIL' }))
      .toEqual({ password: 'La contraseña no puede contener tu email. Elegí otra.' });
    expect(resetErrorsFromApi({ status: 400, body: { errors: { password: 'Es una contraseña muy común.' } } }))
      .toEqual({ password: 'Es una contraseña muy común.' });
    expect(resetErrorsFromApi({ status: 0, message: 'No pudimos conectarnos.' }))
      .toEqual({ form: 'No pudimos conectarnos.' });
  });
});
