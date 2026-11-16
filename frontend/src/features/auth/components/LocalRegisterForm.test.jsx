import { expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { AuthProvider } from '../../../auth/AuthContext.jsx';
import { registerWithPassword } from '../../../api/authApi.js';
import { ApiError } from '../../../api/httpClient.js';
import { authResponse } from '../../../test/fixtures/auth.js';
import LocalRegisterForm from './LocalRegisterForm.jsx';

vi.mock('../../../api/authApi.js', () => ({ registerWithPassword: vi.fn() }));

function renderForm() {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={['/registrarse']}>
        <Routes>
          <Route path="/registrarse" element={<LocalRegisterForm />} />
          <Route path="/mi-cuenta" element={<h1>Mi cuenta</h1>} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>
  );
}

function fill(overrides = {}) {
  const values = {
    Nombre: ' Ana ',
    Apellido: 'Pérez',
    Email: 'ana.perez@example.com',
    'Teléfono (WhatsApp)': '099 123 456',
    Contraseña: 'tulipan-rojo-2026',
    'Repetir contraseña': 'tulipan-rojo-2026',
    ...overrides,
  };
  Object.entries(values).forEach(([label, value]) =>
    fireEvent.change(screen.getByLabelText(label), { target: { value } })
  );
}

function acceptConsent() {
  fireEvent.click(screen.getByRole('checkbox'));
}

function submit() {
  fireEvent.click(screen.getByRole('button', { name: 'Crear cuenta' }));
}

it('crea la cuenta, guarda la sesión y lleva a Mi cuenta', async () => {
  registerWithPassword.mockResolvedValue(
    authResponse({ accessToken: 'session-test', newAccount: true })
  );
  renderForm();
  fill();
  acceptConsent();
  submit();

  expect(await screen.findByRole('heading', { name: 'Mi cuenta' })).toBeTruthy();
  // El teléfono viaja sin espacios y los textos sin espacios sobrantes
  expect(registerWithPassword).toHaveBeenCalledWith({
    firstName: 'Ana',
    lastName: 'Pérez',
    email: 'ana.perez@example.com',
    phone: '099123456',
    password: 'tulipan-rojo-2026',
  });
  expect(localStorage.getItem('authToken')).toBe('session-test');
  expect(JSON.parse(localStorage.getItem('authProfile'))).toEqual({ firstName: 'Ana' });
});

it('no envía nada si las contraseñas no coinciden o falta el consentimiento', () => {
  renderForm();
  fill({ 'Repetir contraseña': 'otra-contraseña-2026' });
  submit();

  expect(screen.getByText('Las contraseñas no coinciden.')).toBeTruthy();
  expect(screen.getByText('Necesitamos tu consentimiento para crear la cuenta.')).toBeTruthy();
  expect(screen.getByLabelText('Repetir contraseña').getAttribute('aria-invalid')).toBe('true');
  expect(registerWithPassword).not.toHaveBeenCalled();
});

it('valida el formato del teléfono y el largo de la contraseña antes de enviar', () => {
  renderForm();
  fill({ 'Teléfono (WhatsApp)': '12-34', Contraseña: 'corta', 'Repetir contraseña': 'corta' });
  acceptConsent();
  submit();

  expect(screen.getByText(/8 a 15 números/)).toBeTruthy();
  expect(screen.getByText(/entre 8 y 72 caracteres/)).toBeTruthy();
  expect(registerWithPassword).not.toHaveBeenCalled();
});

it.each([
  ['ACCOUNT_USES_GOOGLE', 'Email', /Ingresá con Google/],
  ['ACCOUNT_USES_PASSWORD', 'Email', /Ingresá con tu contraseña/],
  ['PHONE_ALREADY_REGISTERED', 'Teléfono (WhatsApp)', /teléfono ya está registrado/],
])('muestra el conflicto %s junto al campo correspondiente', async (code, label, message) => {
  registerWithPassword.mockRejectedValue(new ApiError('Conflicto', 409, code, { code }));
  renderForm();
  fill();
  acceptConsent();
  submit();

  expect(await screen.findByText(message)).toBeTruthy();
  expect(screen.getByLabelText(label).getAttribute('aria-invalid')).toBe('true');
  expect(localStorage.getItem('authToken')).toBeNull();
});

it('muestra en el campo contraseña los errores de validación del backend', async () => {
  const body = { errors: { passwordUnrelatedToEmail: 'La contraseña no puede contener tu email' } };
  registerWithPassword.mockRejectedValue(new ApiError('Hay datos inválidos', 400, undefined, body));
  renderForm();
  fill();
  acceptConsent();
  submit();

  expect(await screen.findByText('La contraseña no puede contener tu email')).toBeTruthy();
  expect(screen.getByLabelText('Contraseña').getAttribute('aria-invalid')).toBe('true');
});
