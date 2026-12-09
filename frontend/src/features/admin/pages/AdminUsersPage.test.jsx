import { beforeEach, expect, it, vi } from 'vitest';
import { StrictMode } from 'react';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import AdminUsersPage from './AdminUsersPage.jsx';
import ActivateAccountPage from '../../auth/pages/ActivateAccountPage.jsx';
import { useAuth } from '../../../auth/AuthContext.jsx';
import * as api from '../../../api/usersApi.js';

vi.mock('../../../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('../../../api/usersApi.js', () => ({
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
  fireEvent.click(screen.getByRole('button', { name: 'Colaboradores' }));
  await waitFor(() =>
    expect(api.listUsers).toHaveBeenLastCalledWith('COLLABORATOR', 0, expect.any(AbortSignal))
  );
  fireEvent.click(await screen.findByRole('button', { name: 'Editar Ana' }));
  expect(screen.getByRole('dialog', { name: 'Editar usuario' })).toBeTruthy();
  fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Cambio cancelado' } });
  fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
  fireEvent.click(screen.getByRole('button', { name: 'Descartar' }));
  expect(screen.queryByRole('dialog')).toBeNull();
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
  fireEvent.click(await screen.findByRole('button', { name: 'Deshabilitar Ana' }));
  expect(screen.getByRole('dialog', { name: 'Deshabilitar acceso' })).toBeTruthy();
  expect(api.setUserEnabled).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
  expect(screen.queryByRole('dialog')).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Deshabilitar Ana' }));
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar deshabilitación' }));
  await waitFor(() => expect(api.setUserEnabled).toHaveBeenCalledWith(account.id, false));
});
it('shows API validation errors without losing the form', async () => {
  api.saveUser.mockRejectedValue({
    message: 'Hay datos inválidos',
    body: { errors: { email: 'Correo duplicado' } },
  });
  show();
  fireEvent.click(await screen.findByRole('button', { name: 'Editar Ana' }));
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
it('sends a verified email change from the edit dialog', async () => {
  api.requestEmailChange.mockResolvedValue(null);
  show();
  fireEvent.click(await screen.findByRole('button', { name: 'Editar Ana' }));
  fireEvent.change(screen.getByLabelText(/Nuevo correo/), { target: { value: 'nuevo@example.test' } });
  fireEvent.click(screen.getByRole('button', { name: 'Enviar verificación' }));
  await waitFor(() => expect(api.requestEmailChange).toHaveBeenCalledWith('user13', 'nuevo@example.test'));
  expect(await screen.findByText(/Enviamos el enlace de verificación a nuevo@example.test/)).toBeTruthy();
  expect(screen.getByRole('dialog', { name: 'Editar usuario' })).toBeTruthy();
});
it('does not offer disabling your own active account and lets pending invitations be resent', async () => {
  api.listUsers.mockResolvedValue({ content: [
    { ...account, id: 'admin13', name: 'Leniza', role: 'ADMIN' },
    { ...account, id: 'pending', name: 'Sofía', status: 'DISABLED', hasAccess: false },
  ], last: true });
  api.inviteUser.mockResolvedValue(null);
  show();
  expect(await screen.findByText('Pendiente de activación')).toBeTruthy();
  expect(screen.queryByRole('button', { name: 'Deshabilitar Leniza' })).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Reenviar activación a Sofía' }));
  await waitFor(() => expect(api.inviteUser).toHaveBeenCalledWith('pending'));
});
it('searches by name, email or phone across every page, ignoring accents', async () => {
  api.listUsers.mockImplementation((role, page) => Promise.resolve(page === 0
    ? { content: [account, { ...account, id: 'p1', name: 'Pedro', email: 'pedro@example.test' }], last: false }
    : { content: [{ ...account, id: 'l1', name: 'Lucía Fernández', email: 'lucia@example.test', phone: '099111222' }], last: true }));
  show();
  await screen.findByText('Ana');
  fireEvent.change(screen.getByLabelText('Buscar usuarios'), { target: { value: 'lucia' } });
  expect(await screen.findByText('Lucía Fernández')).toBeTruthy();
  expect(screen.queryByText('Ana')).toBeNull();
  expect(api.listUsers).toHaveBeenCalledWith('', 1, expect.any(AbortSignal));
  expect(screen.queryByRole('navigation', { name: 'Páginas de usuarios' })).toBeNull();
  fireEvent.change(screen.getByLabelText('Buscar usuarios'), { target: { value: '111222' } });
  await waitFor(() => expect(screen.getByText('Lucía Fernández')).toBeTruthy());
  fireEvent.change(screen.getByLabelText('Buscar usuarios'), { target: { value: 'nadie' } });
  expect(await screen.findByText('No encontramos usuarios para “nadie”.')).toBeTruthy();
});
it('saves the optional identity document only for clients, and lets it be cleared', async () => {
  api.listUsers.mockResolvedValue({ content: [{ ...account, role: 'CUSTOMER', identityDocument: '12345678' }], last: true });
  api.saveUser.mockResolvedValue({});
  show();
  fireEvent.click(await screen.findByRole('button', { name: /Editar/ }));
  const field = screen.getByLabelText(/Cédula de identidad/);
  expect(field).toHaveValue('12345678');
  fireEvent.change(field, { target: { value: '1.234.567-8' } });
  fireEvent.submit(screen.getByRole('form'));
  await waitFor(() => expect(api.saveUser).toHaveBeenLastCalledWith(
    expect.objectContaining({ identityDocument: '1.234.567-8' }), 'user13'));

  fireEvent.click(await screen.findByRole('button', { name: /Editar/ }));
  fireEvent.change(screen.getByLabelText(/Cédula de identidad/), { target: { value: '  ' } });
  fireEvent.submit(screen.getByRole('form'));
  await waitFor(() => expect(api.saveUser).toHaveBeenLastCalledWith(
    expect.objectContaining({ identityDocument: null }), 'user13'));

  fireEvent.click(await screen.findByRole('button', { name: /Editar/ }));
  fireEvent.change(screen.getByLabelText('Rol'), { target: { value: 'COLLABORATOR' } });
  expect(screen.queryByLabelText(/Cédula de identidad/)).toBeNull();
});
