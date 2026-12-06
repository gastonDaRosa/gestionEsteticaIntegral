import { expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { AuthProvider } from '../../../auth/AuthContext.jsx';
import { loginWithPassword } from '../../../api/authApi.js';
import { ApiError } from '../../../api/httpClient.js';
import { authResponse } from '../../../test/fixtures/auth.js';
import LocalLoginForm from './LocalLoginForm.jsx';

vi.mock('../../../api/authApi.js', () => ({ loginWithPassword: vi.fn() }));

function renderForm(initialPath = '/ingresar', returnTo) {
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[initialPath]}>
        <Routes>
          <Route path="/ingresar" element={<LocalLoginForm returnTo={returnTo} />} />
          <Route path="/admin/agenda" element={<h1>Disponibilidad administrativa</h1>} />
          <Route path="/mi-cuenta" element={<h1>Mi cuenta</h1>} />
          <Route path="/admin" element={<h1>Panel</h1>} />
          <Route path="/reservar" element={<h1>Solicitar una reserva</h1>} />
          <Route path="/reservas/:bookingId/pago/retorno/:result"
            element={<h1>Resultado del pago</h1>} />
        </Routes>
      </MemoryRouter>
    </AuthProvider>
  );
}

function tokenWithRole(role) {
  return `header.${btoa(JSON.stringify({ role }))}.signature`;
}

it('el ingreso del personal vuelve al destino administrativo indicado', async () => {
  loginWithPassword.mockResolvedValue(authResponse({ accessToken: tokenWithRole('ADMIN') }));
  renderForm('/ingresar', '/admin/agenda');
  fill(); submit();
  expect(await screen.findByRole('heading', { name: 'Disponibilidad administrativa' })).toBeTruthy();
});

it('un colaborador que ingresa desde el panel vuelve al destino administrativo', async () => {
  loginWithPassword.mockResolvedValue(authResponse({ accessToken: tokenWithRole('COLLABORATOR') }));
  renderForm('/ingresar', '/admin/agenda');
  fill(); submit();
  expect(await screen.findByRole('heading', { name: 'Disponibilidad administrativa' })).toBeTruthy();
});

it('una clienta que ingresa desde el login del personal va a Mi cuenta, no al panel', async () => {
  loginWithPassword.mockResolvedValue(authResponse({ accessToken: tokenWithRole('CUSTOMER') }));
  renderForm('/ingresar', '/admin/agenda');
  fill(); submit();
  expect(await screen.findByRole('heading', { name: 'Mi cuenta' })).toBeTruthy();
});

it('lleva al colaborador al panel cuando ingresa desde el login público', async () => {
  loginWithPassword.mockResolvedValue(authResponse({ accessToken: tokenWithRole('COLLABORATOR') }));
  renderForm();
  fill(); submit();
  expect(await screen.findByRole('heading', { name: 'Panel' })).toBeTruthy();
});

function fill({ email = 'ana.perez@example.com', password = 'tulipan-rojo-2026' } = {}) {
  fireEvent.change(screen.getByLabelText('Email'), { target: { value: email } });
  fireEvent.change(screen.getByLabelText('Contraseña'), { target: { value: password } });
}

function submit() {
  fireEvent.click(screen.getByRole('button', { name: 'Ingresar' }));
}

it('inicia sesión, guarda el token y lleva a Mi cuenta', async () => {
  loginWithPassword.mockResolvedValue(authResponse({ accessToken: 'session-login' }));
  renderForm();
  fill({ email: '  ana.perez@example.com ' });
  submit();

  expect(await screen.findByRole('heading', { name: 'Mi cuenta' })).toBeTruthy();
  expect(loginWithPassword).toHaveBeenCalledWith({
    email: 'ana.perez@example.com',
    password: 'tulipan-rojo-2026',
  });
  expect(localStorage.getItem('authToken')).toBe('session-login');
});

it('no envía nada si falta el email o la contraseña', () => {
  renderForm();
  fill({ email: 'no-es-un-email', password: '' });
  submit();

  expect(screen.getByText('Ingresá un email válido.')).toBeTruthy();
  expect(screen.getByText('Ingresá tu contraseña.')).toBeTruthy();
  expect(loginWithPassword).not.toHaveBeenCalled();
});

it('con credenciales incorrectas muestra un mensaje genérico y borra la contraseña', async () => {
  loginWithPassword.mockRejectedValue(new ApiError('Debe iniciar sesión', 401));
  renderForm();
  fill();
  submit();

  expect((await screen.findByRole('alert')).textContent).toBe('Email o contraseña incorrectos.');
  expect(screen.getByLabelText('Contraseña').value).toBe('');
  expect(screen.getByLabelText('Email').value).toBe('ana.perez@example.com');
  expect(localStorage.getItem('authToken')).toBeNull();
});

it('si el backend no responde muestra un error general', async () => {
  loginWithPassword.mockRejectedValue(new ApiError('HTTP Error 500', 500));
  renderForm();
  fill();
  submit();

  expect((await screen.findByRole('alert')).textContent).toBe(
    'No pudimos iniciar sesión. Probá de nuevo.'
  );
});
it('después del ingreso vuelve al turno elegido', async () => {
  loginWithPassword.mockResolvedValue(authResponse({ accessToken: 'session-login' }));
  const selected = '/reservar?professionalServiceId=123&startsAt=2035-06-08T10%3A00';
  renderForm('/ingresar?returnTo=' + encodeURIComponent(selected));
  fill();
  submit();
  expect(await screen.findByRole('heading', { name: 'Solicitar una reserva' })).toBeTruthy();
});

it('después del ingreso vuelve al resultado de Mercado Pago', async () => {
  loginWithPassword.mockResolvedValue(authResponse({ accessToken: 'session-login' }));
  const target = '/reservas/223e4567-e89b-42d3-a456-426614174000/pago/retorno/aprobado';
  renderForm('/ingresar?returnTo=' + encodeURIComponent(target));
  fill();
  submit();
  expect(await screen.findByRole('heading', { name: 'Resultado del pago' })).toBeTruthy();
});

it('lleva al personal al panel cuando ingresa desde el login público', async () => {
  const payload = btoa(JSON.stringify({ role: 'ADMIN' }));
  loginWithPassword.mockResolvedValue(authResponse({ accessToken: `header.${payload}.signature` }));
  renderForm();
  fill(); submit();
  expect(await screen.findByRole('heading', { name: 'Panel' })).toBeTruthy();
});

it('ofrece recuperar el acceso debajo de la contraseña (CU07)', () => {
  renderForm();
  expect(screen.getByRole('link', { name: '¿Olvidaste tu contraseña?' }).getAttribute('href'))
    .toBe('/recuperar-acceso');
});
