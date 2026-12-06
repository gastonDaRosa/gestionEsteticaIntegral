import { afterEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { resendEmailVerification } from '../../../api/profileApi.js';
import { useAuth } from '../../../auth/AuthContext.jsx';
import EmailVerificationBanner from './EmailVerificationBanner.jsx';

vi.mock('../../../api/profileApi.js', () => ({ resendEmailVerification: vi.fn() }));
vi.mock('../../../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));

afterEach(() => vi.clearAllMocks());

function renderAt(path, auth) {
  useAuth.mockReturnValue(auth);
  return render(
    <MemoryRouter initialEntries={[path]}>
      <EmailVerificationBanner />
    </MemoryRouter>
  );
}

const unverified = { isAuthenticated: true, profile: { email: 'ana@example.com', emailVerified: false } };

it('avisa a quien no confirmó el correo y reenvía el enlace', async () => {
  resendEmailVerification.mockResolvedValue(undefined);
  renderAt('/mis-turnos', unverified);

  expect(screen.getByText(/ana@example.com/)).toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: 'Reenviar el enlace' }));

  expect(await screen.findByRole('status')).toHaveTextContent('revisá tu bandeja');
  expect(resendEmailVerification).toHaveBeenCalledTimes(1);
  expect(screen.getByRole('button', { name: 'Reenviar el enlace' })).toBeDisabled();
});

it('muestra un error si el reenvío falla', async () => {
  resendEmailVerification.mockRejectedValue(new Error('500'));
  renderAt('/mis-turnos', unverified);

  fireEvent.click(screen.getByRole('button', { name: 'Reenviar el enlace' }));

  expect(await screen.findByRole('status')).toHaveTextContent('No pudimos reenviarlo');
});

it.each([
  ['sin sesión', '/', { isAuthenticated: false, profile: null }],
  ['correo verificado', '/', { isAuthenticated: true, profile: { email: 'a@b.com', emailVerified: true } }],
  ['perfil viejo sin el campo', '/', { isAuthenticated: true, profile: { email: 'a@b.com' } }],
  ['en la pantalla de verificación', '/verificar-correo', unverified],
])('no se muestra %s', (_name, path, auth) => {
  const { container } = renderAt(path, auth);
  expect(container).toBeEmptyDOMElement();
});
