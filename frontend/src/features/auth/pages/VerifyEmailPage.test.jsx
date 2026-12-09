import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { StrictMode } from 'react';
import { MemoryRouter } from 'react-router-dom';
import { confirmEmailVerification } from '../../../api/authApi.js';
import { ApiError } from '../../../api/httpClient.js';
import { useAuth } from '../../../auth/AuthContext.jsx';
import VerifyEmailPage from './VerifyEmailPage.jsx';

vi.mock('../../../api/authApi.js', () => ({ confirmEmailVerification: vi.fn() }));
vi.mock('../../../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));

const refreshProfile = vi.fn();

beforeEach(() => {
  useAuth.mockReturnValue({ isAuthenticated: true, refreshProfile });
});

afterEach(() => {
  vi.clearAllMocks();
  window.history.replaceState(null, '', '/');
});

function renderWithLink(hash = '#token=enlace-de-prueba') {
  window.history.replaceState(null, '', '/verificar-correo' + hash);
  return render(
    <StrictMode>
      <MemoryRouter initialEntries={['/verificar-correo']}>
        <VerifyEmailPage />
      </MemoryRouter>
    </StrictMode>
  );
}

it('confirma el correo una sola vez, saca el token de la barra y actualiza el perfil', async () => {
  confirmEmailVerification.mockResolvedValue(undefined);
  renderWithLink();

  expect(await screen.findByText(/confirmamos tu correo/)).toBeInTheDocument();
  expect(confirmEmailVerification).toHaveBeenCalledTimes(1);
  expect(confirmEmailVerification).toHaveBeenCalledWith('enlace-de-prueba');
  expect(window.location.hash).toBe('');
  expect(refreshProfile).toHaveBeenCalled();
  expect(screen.getByRole('link', { name: 'Ver mis turnos' })).toHaveAttribute('href', '/mis-turnos');
});

it('explica que el enlace venció o ya se usó', async () => {
  confirmEmailVerification.mockRejectedValue(
    new ApiError('El enlace no es válido o venció', 422, 'INVALID_VERIFICATION_TOKEN')
  );
  renderWithLink();

  expect(await screen.findByRole('alert')).toHaveTextContent('ya se usó o venció');
});

it('sin token no llama a la API y pide ingresar si no hay sesión', () => {
  useAuth.mockReturnValue({ isAuthenticated: false, refreshProfile });
  renderWithLink('');

  expect(confirmEmailVerification).not.toHaveBeenCalled();
  expect(screen.getByRole('alert')).toHaveTextContent('Falta el enlace');
  expect(screen.getByRole('link', { name: 'Ingresar' })).toHaveAttribute('href', '/ingresar');
});

it('un error de red no se confunde con un enlace vencido', async () => {
  confirmEmailVerification.mockRejectedValue(new ApiError('Sin conexión', 0));
  renderWithLink();

  expect(await screen.findByRole('alert')).toHaveTextContent('Revisá tu conexión');
});
