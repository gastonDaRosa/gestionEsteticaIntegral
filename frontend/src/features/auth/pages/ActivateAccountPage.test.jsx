import { afterEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { activateAccount } from '../../../api/usersApi.js';
import { ApiError } from '../../../api/httpClient.js';
import ActivateAccountPage from './ActivateAccountPage.jsx';

vi.mock('../../../api/usersApi.js', () => ({ activateAccount: vi.fn() }));

afterEach(() => {
  vi.clearAllMocks();
  window.history.replaceState(null, '', '/');
});

function renderWithLink(hash = '#token=enlace-de-prueba') {
  window.history.replaceState(null, '', '/activar-cuenta' + hash);
  return render(
    <MemoryRouter initialEntries={['/activar-cuenta']}>
      <ActivateAccountPage />
    </MemoryRouter>
  );
}

function choose(password, confirmation = password) {
  fireEvent.change(screen.getByLabelText('Contraseña'), { target: { value: password } });
  fireEvent.change(screen.getByLabelText('Repetir contraseña'), { target: { value: confirmation } });
  fireEvent.click(screen.getByRole('button', { name: 'Activar cuenta' }));
}

it('valida en el formulario antes de llamar a la API', () => {
  renderWithLink();
  choose('corta', 'otra');

  expect(screen.getByText('La contraseña debe tener entre 8 y 72 caracteres.')).toBeInTheDocument();
  expect(screen.getByText('Las contraseñas no coinciden.')).toBeInTheDocument();
  expect(activateAccount).not.toHaveBeenCalled();
});

it('un enlace vencido muestra el aviso con las salidas posibles', async () => {
  activateAccount.mockRejectedValue(new ApiError('El enlace no es válido o venció', 422, 'ACCOUNT_RULE'));
  renderWithLink();
  choose('Clave.Segura.2026');

  expect(await screen.findByRole('alert')).toHaveTextContent('Pedile al salón que te envíe uno nuevo');
  expect(screen.getByRole('link', { name: 'Ingresar' })).toHaveAttribute('href', '/ingresar');
  expect(screen.queryByRole('form')).toBeNull();
});

it('la contraseña con el email se marca en el campo', async () => {
  activateAccount.mockRejectedValue(new ApiError('La contraseña no puede contener tu email', 422, 'ACCOUNT_RULE'));
  renderWithLink();
  choose('Clave.Segura.2026');

  expect(await screen.findByText('La contraseña no puede contener tu email. Elegí otra.')).toBeInTheDocument();
  expect(screen.getByRole('form', { name: 'Activar tu cuenta' })).toBeInTheDocument();
});

it('sin token avisa que falta el enlace', () => {
  renderWithLink('');

  expect(screen.getByRole('alert')).toHaveTextContent('Falta el enlace de activación');
});
