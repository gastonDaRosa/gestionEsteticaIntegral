import { beforeEach, expect, it, vi } from 'vitest';
import { StrictMode } from 'react';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import AdminUsersPage from './AdminUsersPage.jsx';
import ActivateAccountPage from './ActivateAccountPage.jsx';
import { useAuth } from '../auth/AuthContext.jsx';
import * as api from '../api/usersApi.js';

vi.mock('../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('../api/usersApi.js', () => ({
  listUsers: vi.fn(),
  saveUser: vi.fn(),
  setUserEnabled: vi.fn(),
  inviteUser: vi.fn(),
  requestEmailChange: vi.fn(),
  findClients: vi.fn(),
  activateAccount: vi.fn(),
}));
const account = {
  id: 'user13',
  name: 'Ana',
  email: 'ana@example.test',
  phone: '',
  role: 'COLLABORATOR',
  permissions: [],
  status: 'ACTIVE',
  hasAccess: true,
};
beforeEach(() => {
  vi.clearAllMocks();
  useAuth.mockReturnValue({ isAuthenticated: true, role: 'ADMIN', profile: { id: 'admin13' } });
  api.listUsers.mockResolvedValue({ content: [account], last: true });
  api.findClients.mockResolvedValue({ content: [] });
});
function show() {
  return render(
    <MemoryRouter>
      <Routes>
        <Route path="/" element={<AdminUsersPage />} />
        <Route path="/ingresar" element={<h1>Ingresar</h1>} />
      </Routes>
    </MemoryRouter>
  );
}

it('denies customers and visitors before loading accounts', () => {
  useAuth.mockReturnValue({ isAuthenticated: true, role: 'CUSTOMER' });
  const view = show();
  expect(screen.getByRole('heading', { name: 'Acceso restringido' })).toBeTruthy();
  expect(api.listUsers).not.toHaveBeenCalled();
  view.unmount();
  useAuth.mockReturnValue({ isAuthenticated: false });
  show();
  expect(screen.getByRole('heading', { name: 'Ingresar' })).toBeTruthy();
});
it('filters accounts and cancels an edit without saving', async () => {
  show();
  await screen.findByText('Ana');
  fireEvent.change(screen.getByLabelText('Filtrar por rol'), { target: { value: 'COLLABORATOR' } });
  await waitFor(() =>
    expect(api.listUsers).toHaveBeenLastCalledWith('COLLABORATOR', 0, expect.any(AbortSignal))
  );
  fireEvent.click(await screen.findByRole('button', { name: 'Editar' }));
  fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Cambio cancelado' } });
  fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
  expect(api.saveUser).not.toHaveBeenCalled();
});
it('creates a collaborator with explicit permissions and no password', async () => {
  show();
  fireEvent.click(screen.getByRole('button', { name: 'Nuevo usuario' }));
  fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Colaborador nuevo' } });
  fireEvent.change(screen.getByLabelText('Correo de acceso'), {
    target: { value: 'staff@example.test' },
  });
  fireEvent.change(screen.getByLabelText('Rol'), { target: { value: 'COLLABORATOR' } });
  fireEvent.click(screen.getByLabelText('Configurar disponibilidad'));
  fireEvent.submit(screen.getByRole('form', { name: 'Nuevo usuario' }));
  await waitFor(() =>
    expect(api.saveUser).toHaveBeenCalledWith(
      expect.objectContaining({ role: 'COLLABORATOR', permissions: ['MANAGE_AGENDA'] }),
      undefined
    )
  );
  expect(await screen.findByRole('status')).toBeTruthy();
});
it('requires confirmation before disabling an account', async () => {
  // jsdom does not implement the native dialog lifecycle.
  HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
  HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
  show();
  fireEvent.click(await screen.findByRole('button', { name: 'Deshabilitar' }));
  expect(screen.getByRole('dialog', { name: 'Deshabilitar acceso' })).toBeTruthy();
  expect(api.setUserEnabled).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
  expect(screen.queryByRole('dialog')).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Deshabilitar' }));
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar deshabilitación' }));
  await waitFor(() => expect(api.setUserEnabled).toHaveBeenCalledWith(account.id, false));
});
it('shows API validation errors without losing the form', async () => {
  api.saveUser.mockRejectedValue({
    message: 'Hay datos inválidos',
    body: { errors: { email: 'Correo duplicado' } },
  });
  show();
  fireEvent.click(await screen.findByRole('button', { name: 'Editar' }));
  fireEvent.submit(screen.getByRole('form', { name: 'Editar usuario' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Correo duplicado');
  expect(screen.getByRole('form', { name: 'Editar usuario' })).toBeTruthy();
});
it('activates once using the fragment token and removes it from the address', async () => {
  window.history.replaceState(null, '', '/activar-cuenta#token=single-use-token');
  render(
    <StrictMode>
      <MemoryRouter>
        <ActivateAccountPage />
      </MemoryRouter>
    </StrictMode>
  );
  expect(window.location.hash).toBe('');
  fireEvent.change(screen.getByLabelText('Contraseña'), { target: { value: 'Secure!Random789' } });
  fireEvent.change(screen.getByLabelText('Repetir contraseña'), {
    target: { value: 'Secure!Random789' },
  });
  fireEvent.click(screen.getByRole('button', { name: 'Activar cuenta' }));
  await waitFor(() =>
    expect(api.activateAccount).toHaveBeenCalledWith('single-use-token', 'Secure!Random789')
  );
  expect(await screen.findByRole('link', { name: 'Iniciar sesión' })).toBeTruthy();
  window.history.replaceState(null, '', '/');
});
