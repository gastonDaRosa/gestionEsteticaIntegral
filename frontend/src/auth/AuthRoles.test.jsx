import { afterEach, expect, it } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { AuthProvider, useAuth } from './AuthContext.jsx';

afterEach(() => {
  cleanup();
  localStorage.clear();
});

function SessionProbe() {
  const { role, isAuthenticated, endSession } = useAuth();
  return (
    <>
      <p>{isAuthenticated ? role || 'Sin rol' : 'Sin sesión'}</p>
      <button onClick={endSession}>Salir</button>
    </>
  );
}

it('recupera el rol del JWT propio y lo elimina al cerrar sesión', () => {
  // Solo prueba la lectura para la interfaz; este token sintético no autentica la API.
  const payload = btoa(JSON.stringify({ role: 'ADMIN' }));
  localStorage.setItem('authToken', `header.${payload}.signature`);
  localStorage.setItem('authTokenExpiresAt', String(Date.now() + 60000));
  render(
    <AuthProvider>
      <SessionProbe />
    </AuthProvider>
  );
  expect(screen.getByText('ADMIN')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Salir' }));
  expect(screen.getByText('Sin sesión')).toBeTruthy();
});

it('no concede un rol si el token almacenado no contiene claims legibles', () => {
  localStorage.setItem('authToken', 'invalid');
  localStorage.setItem('authTokenExpiresAt', String(Date.now() + 60000));
  render(
    <AuthProvider>
      <SessionProbe />
    </AuthProvider>
  );
  expect(screen.getByText('Sin rol')).toBeTruthy();
});
