import { expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import App from '../App.jsx';
import { AuthProvider } from './AuthContext.jsx';
import { getProfile } from '../api/profileApi.js';
import { ApiError } from '../api/httpClient.js';

vi.mock('../api/profileApi.js', () => ({ getProfile: vi.fn() }));
vi.mock('../features/booking/hooks/useMyBookings.js', () => ({
  default: () => ({ bookings: [], error: '', reload: vi.fn() }),
}));
vi.mock('../features/catalog/hooks/usePublicServices.js', () => ({
  default: () => ({ services: [], error: false, retry: vi.fn() }),
}));
vi.mock('@react-oauth/google', () => ({
  GoogleLogin: () => null,
  useGoogleOneTapLogin: () => {},
}));

const PROFILE = {
  id: '6f1c2b1e-0000-4000-8000-000000000001',
  firstName: 'Ana',
  lastName: 'Pérez',
  email: 'ana.perez@example.com',
  role: 'CUSTOMER',
};

function storeSession() {
  localStorage.setItem('authToken', 'stored-session');
  localStorage.setItem('authTokenExpiresAt', String(Date.now() + 3600000));
}

function renderAt(path) {
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[path]}>
        <App />
      </MemoryRouter>
    </AuthProvider>
  );
}

it('al abrir con sesión pide el perfil y saluda con el nombre del backend', async () => {
  storeSession();
  getProfile.mockResolvedValue(PROFILE);
  renderAt('/mi-cuenta');

  expect(await screen.findByRole('heading', { name: 'Hola, Ana' })).toBeTruthy();
  expect(getProfile).toHaveBeenCalledTimes(1);
  expect(JSON.parse(localStorage.getItem('authProfile'))).toEqual(PROFILE);
});

it('muestra nombre completo y email en Mi perfil', async () => {
  storeSession();
  getProfile.mockResolvedValue(PROFILE);
  renderAt('/mi-perfil');

  expect(await screen.findByText('Ana Pérez')).toBeTruthy();
  expect(screen.getByText('ana.perez@example.com')).toBeTruthy();
  expect(screen.queryByText(/próximamente/)).toBeNull();
});

it('sin nombre (cuenta del salón) muestra solo el email', async () => {
  storeSession();
  getProfile.mockResolvedValue({ ...PROFILE, firstName: null, lastName: null, role: 'ADMIN' });
  renderAt('/mi-perfil');

  expect(await screen.findByText('ana.perez@example.com')).toBeTruthy();
  expect(screen.queryByText('Nombre')).toBeNull();
});

it('si la API rechaza el token cierra la sesión', async () => {
  storeSession();
  getProfile.mockRejectedValue(new ApiError('Debe iniciar sesión', 401));
  renderAt('/mi-cuenta');

  expect(await screen.findByRole('heading', { name: 'Ingresar' })).toBeTruthy();
  expect(localStorage.getItem('authToken')).toBeNull();
});

it('si falla la red mantiene la sesión', async () => {
  storeSession();
  localStorage.setItem('authProfile', JSON.stringify({ firstName: 'Lucía' }));
  getProfile.mockRejectedValue(new TypeError('Failed to fetch'));
  renderAt('/mi-cuenta');

  expect(await screen.findByRole('heading', { name: 'Hola, Lucía' })).toBeTruthy();
  expect(localStorage.getItem('authToken')).toBe('stored-session');
});

it('sin sesión no llama a la API', () => {
  renderAt('/');
  expect(getProfile).not.toHaveBeenCalled();
});
