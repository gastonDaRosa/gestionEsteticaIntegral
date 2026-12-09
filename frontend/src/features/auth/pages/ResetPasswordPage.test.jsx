import { afterEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { confirmPasswordRecovery } from '../../../api/authApi.js';
import { ApiError } from '../../../api/httpClient.js';
import ResetPasswordPage from './ResetPasswordPage.jsx';

vi.mock('../../../api/authApi.js', () => ({ confirmPasswordRecovery: vi.fn() }));

afterEach(() => window.history.replaceState(null, '', '/'));

function renderWithLink(hash = '#token=enlace-de-prueba') {
  window.history.replaceState(null, '', '/restablecer-contrasena' + hash);
  return render(
    <MemoryRouter initialEntries={['/restablecer-contrasena']}>
      <ResetPasswordPage />
    </MemoryRouter>
  );
}

function choose(password, confirmation = password) {
  fireEvent.change(screen.getByLabelText('Contraseña nueva'), { target: { value: password } });
  fireEvent.change(screen.getByLabelText('Repetir contraseña nueva'), { target: { value: confirmation } });
  fireEvent.click(screen.getByRole('button', { name: 'Guardar contraseña' }));
}

it('cambia la contraseña con el token del enlace y lo saca de la barra de direcciones', async () => {
  confirmPasswordRecovery.mockResolvedValue(undefined);
  renderWithLink();
  expect(window.location.hash).toBe('');

  choose('Nueva.Clave.2026');

  expect(await screen.findByText('Listo, cambiamos tu contraseña. Ya podés ingresar con la nueva.')).toBeTruthy();
  expect(confirmPasswordRecovery).toHaveBeenCalledWith('enlace-de-prueba', 'Nueva.Clave.2026');
  expect(screen.getByRole('link', { name: 'Ingresar' }).getAttribute('href')).toBe('/ingresar');
});

it('no envía si las contraseñas no coinciden', () => {
  renderWithLink();
  choose('Nueva.Clave.2026', 'Otra.Clave.2026');

  expect(screen.getByText('Las contraseñas no coinciden.')).toBeTruthy();
  expect(confirmPasswordRecovery).not.toHaveBeenCalled();
});

it('ofrece pedir un enlace nuevo si el enlace venció o ya se usó', async () => {
  confirmPasswordRecovery.mockRejectedValue(
    new ApiError('El enlace no es válido o venció', 422, 'INVALID_RECOVERY_TOKEN')
  );
  renderWithLink();
  choose('Nueva.Clave.2026');

  expect((await screen.findByRole('alert')).textContent).toMatch('ya se usó o venció');
  expect(screen.getByRole('link', { name: 'Pedir un enlace nuevo' }).getAttribute('href'))
    .toBe('/recuperar-acceso');
  expect(screen.queryByRole('form', { name: 'Elegir una contraseña nueva' })).toBeNull();
});

it('muestra junto al campo que la contraseña no puede contener el email', async () => {
  confirmPasswordRecovery.mockRejectedValue(
    new ApiError('La contraseña no puede contener tu email', 422, 'PASSWORD_CONTAINS_EMAIL')
  );
  renderWithLink();
  choose('Martina.2026!');

  expect(await screen.findByText('La contraseña no puede contener tu email. Elegí otra.')).toBeTruthy();
  expect(screen.getByLabelText('Contraseña nueva').getAttribute('aria-invalid')).toBe('true');
});

it('sin token en el enlace no muestra el formulario', () => {
  renderWithLink('');

  expect(screen.getByRole('alert').textContent).toMatch('Falta el enlace de recuperación');
  expect(screen.queryByLabelText('Contraseña nueva')).toBeNull();
});
