import { afterEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import App from '../App.jsx';
import { AuthProvider } from './AuthContext.jsx';
import { authenticateWithGoogle } from '../api/authApi.js';

vi.mock('../api/authApi.js', () => ({ authenticateWithGoogle: vi.fn() }));
vi.mock('@react-oauth/google', () => ({
  GoogleLogin: ({ onSuccess }) => (
    <button onClick={() => onSuccess({ credential: 'google-test' })}>Continuar con Google</button>
  ),
  useGoogleOneTapLogin: () => {},
}));

afterEach(() => {
  cleanup();
  localStorage.clear();
  vi.restoreAllMocks();
});

function renderSession(path) {
  vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
  return render(
    <AuthProvider>
      <MemoryRouter initialEntries={[path]}>
        <App />
      </MemoryRouter>
    </AuthProvider>
  );
}

it('lleva a Mi cuenta al ingresar y vuelve al acceso público al salir', async () => {
  authenticateWithGoogle.mockResolvedValue({ accessToken: 'session-test', expiresInSeconds: 3600 });
  renderSession('/ingresar');
  fireEvent.click(screen.getByRole('button', { name: 'Continuar con Google' }));
  expect(await screen.findByRole('heading', { name: /Qué bueno verte/ })).toBeTruthy();
  expect(screen.queryByRole('link', { name: 'Registrarse' })).toBeNull();
  fireEvent.click(screen.getByText('Mi cuenta', { selector: 'summary' }));
  fireEvent.click(screen.getByRole('button', { name: 'Salir' }));
  expect(await screen.findByRole('heading', { name: 'Ingresar' })).toBeTruthy();
  expect(localStorage.getItem('authToken')).toBeNull();
});

it('impide entrar a Mi cuenta sin sesión', () => {
  renderSession('/mi-cuenta');
  expect(screen.getByRole('heading', { name: 'Ingresar' })).toBeTruthy();
});

it.each(['/', '/ingresar', '/registrarse', '/mi-cuenta'])(
  'recupera la sesión guardada al abrir %s',
  (path) => {
    localStorage.setItem('authToken', 'stored-session');
    localStorage.setItem('authTokenExpiresAt', String(Date.now() + 3600000));
    renderSession(path);
    expect(screen.getByRole('heading', { name: /Qué bueno verte/ })).toBeTruthy();
  }
);

it.each([
  ['/mis-turnos', 'Mis turnos'],
  ['/mis-cuponeras', 'Mis cuponeras'],
  ['/mi-perfil', 'Mi perfil'],
])('protege la sección privada %s', (path) => {
  renderSession(path);
  expect(screen.getByRole('heading', { name: 'Ingresar' })).toBeTruthy();
});

it('personaliza la bienvenida y conecta los accesos de la cuenta', () => {
  localStorage.setItem('authToken', 'stored-session');
  localStorage.setItem('authTokenExpiresAt', String(Date.now() + 3600000));
  localStorage.setItem('authProfile', JSON.stringify({ firstName: 'Lucía' }));
  renderSession('/mi-cuenta');
  expect(screen.getByRole('heading', { name: /de nuevo, Lucía/ })).toBeTruthy();
  fireEvent.click(screen.getByRole('link', { name: 'Ver mis turnos' }));
  expect(screen.getByRole('heading', { level: 1, name: 'Mis turnos' })).toBeTruthy();
  fireEvent.click(screen.getByRole('link', { name: 'Volver a mi cuenta' }));
  fireEvent.click(screen.getByRole('link', { name: 'Mis cuponeras' }));
  expect(screen.getByRole('heading', { level: 1, name: 'Mis cuponeras' })).toBeTruthy();
  fireEvent.click(screen.getByRole('link', { name: 'Volver a mi cuenta' }));
  fireEvent.click(within(screen.getByRole('region', { name: 'Tu cuenta' })).getByRole('link', { name: 'Mi perfil' }));
  expect(screen.getByRole('heading', { level: 1, name: 'Mi perfil' })).toBeTruthy();
});
