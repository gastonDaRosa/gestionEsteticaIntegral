import { afterEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { useAuth } from '../../../auth/AuthContext.jsx';
import Header from './Header.jsx';

vi.mock('../../../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));

afterEach(() => vi.clearAllMocks());

function renderHeader() {
  useAuth.mockReturnValue({
    isAuthenticated: true,
    role: 'CUSTOMER',
    profile: { firstName: 'Ana' },
    endSession: vi.fn(),
  });
  return render(
    <MemoryRouter>
      <Header />
      <p>Contenido de la página</p>
    </MemoryRouter>
  );
}

function accountMenu() {
  return screen.getByText('A', { selector: 'summary' }).closest('details');
}

it('cierra el menú de la cuenta al tocar fuera de él', () => {
  renderHeader();
  accountMenu().open = true;

  fireEvent.pointerDown(screen.getByText('Contenido de la página'));

  expect(accountMenu().open).toBe(false);
});

it('no cierra el menú al tocar dentro de él', () => {
  renderHeader();
  accountMenu().open = true;

  fireEvent.pointerDown(screen.getByText('Mi perfil'));

  expect(accountMenu().open).toBe(true);
});
