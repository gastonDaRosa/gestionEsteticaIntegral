import { beforeEach, expect, it, vi } from 'vitest';
import { render, screen, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { useAuth } from './AuthContext.jsx';
import AdminLayout from '../features/admin/AdminLayout.jsx';
import AdminLoginPage from '../features/admin/pages/AdminLoginPage.jsx';
import AccountPage from '../features/account/pages/AccountPage.jsx';

vi.mock('./AuthContext.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('@react-oauth/google', () => ({ GoogleLogin: () => <button>Continuar con Google</button> }));
beforeEach(() => { vi.spyOn(window, 'scrollTo').mockImplementation(() => {}); });
function Location() { const location = useLocation(); return <output>{location.pathname + location.search}</output>; }
function show(path) {
  render(<MemoryRouter initialEntries={[path]}><Location /><Routes>
    <Route path="/admin/ingresar" element={<AdminLoginPage />} />
    <Route path="/admin" element={<AdminLayout />}>
      <Route index element={<h1>Panel</h1>} />
      <Route path="agenda" element={<h1>Agenda</h1>} />
    </Route>
    <Route path="/mi-cuenta" element={<AccountPage />} />
  </Routes></MemoryRouter>);
}
it('redirige visitantes al ingreso del personal conservando el destino', () => {
  useAuth.mockReturnValue({ isAuthenticated: false }); show('/admin/agenda');
  expect(screen.getByRole('heading', { name: 'Ingreso del personal' })).toBeTruthy();
  expect(screen.getByRole('status').textContent).toBe('/admin/ingresar?returnTo=%2Fadmin%2Fagenda');
  expect(screen.queryByRole('link', { name: 'Registrate' })).toBeNull();
});
it('un cliente no puede ver el panel escribiendo la URL', () => {
  useAuth.mockReturnValue({ isAuthenticated: true, role: 'CUSTOMER' }); show('/admin');
  expect(screen.getByRole('heading', { name: 'Acceso restringido' })).toBeTruthy();
  expect(screen.queryByRole('heading', { name: 'Panel' })).toBeNull();
});
it('un colaborador ve sus turnos y horarios, más los servicios si tiene permiso', () => {
  useAuth.mockReturnValue({ isAuthenticated: true, role: 'COLLABORATOR', permissions: ['MANAGE_SERVICES'] }); show('/admin');
  const navigation = screen.getByRole('navigation', { name: 'Navegación administrativa' });
  expect(within(navigation).getByRole('link', { name: 'Mis horarios' })).toBeTruthy();
  expect(within(navigation).getByRole('link', { name: 'Mis turnos' })).toBeTruthy();
  expect(within(navigation).getByRole('link', { name: 'Servicios' })).toBeTruthy();
  expect(within(navigation).queryByRole('link', { name: 'Horarios del centro' })).toBeNull();
  expect(within(navigation).queryByRole('link', { name: 'Usuarios y roles' })).toBeNull();
});
it('un colaborador con MANAGE_AGENDA puede abrir la agenda del centro', () => {
  useAuth.mockReturnValue({ isAuthenticated: true, role: 'COLLABORATOR', permissions: ['MANAGE_AGENDA'] });
  show('/admin');
  const navigation = screen.getByRole('navigation', { name: 'Navegación administrativa' });
  expect(within(navigation).getByRole('link', { name: 'Horarios del centro' })).toBeTruthy();
  expect(within(navigation).queryByRole('link', { name: 'Servicios' })).toBeNull();
});
it('un colaborador sin permisos adicionales conserva acceso a sus turnos y horarios', () => {
  useAuth.mockReturnValue({ isAuthenticated: true, role: 'COLLABORATOR', permissions: [] }); show('/admin');
  expect(screen.getByRole('heading', { name: 'Panel' })).toBeTruthy();
  const navigation = screen.getByRole('navigation', { name: 'Navegación administrativa' });
  expect(within(navigation).getByRole('link', { name: 'Mis horarios' })).toBeTruthy();
  expect(within(navigation).queryByRole('link', { name: 'Servicios' })).toBeNull();
});
it('el personal autenticado vuelve a su destino sin otro login', () => {
  useAuth.mockReturnValue({ isAuthenticated: true, role: 'ADMIN' }); show('/admin/ingresar?returnTo=%2Fadmin%2Fagenda');
  expect(screen.getByRole('heading', { name: 'Agenda' })).toBeTruthy();
});
it.each(['CUSTOMER', 'ADMIN', 'COLLABORATOR'])('Mi cuenta no muestra acceso administrativo para %s', role => {
  useAuth.mockReturnValue({ isAuthenticated: true, role, permissions: ['MANAGE_AGENDA'] }); show('/mi-cuenta');
  expect(screen.queryByRole('link', { name: 'Administración' })).toBeNull();
});
it('una clienta con sesión que abre el ingreso del personal va a Mi cuenta', () => {
  useAuth.mockReturnValue({ isAuthenticated: true, role: 'CUSTOMER' }); show('/admin/ingresar?returnTo=%2Fadmin%2Fagenda');
  expect(document.querySelector('output').textContent).toBe('/mi-cuenta');
});
