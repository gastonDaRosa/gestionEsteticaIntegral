import { afterEach, expect, it, vi } from 'vitest';
import { act, render, screen } from '@testing-library/react';
import ConnectionStatus from './ConnectionStatus.jsx';

afterEach(() => vi.restoreAllMocks());

it('avisa cuando se pierde la conexión y desaparece al volver', () => {
  render(<ConnectionStatus />);
  expect(screen.queryByText(/Sin conexión/)).toBeNull();
  act(() => { window.dispatchEvent(new Event('offline')); });
  expect(screen.getByRole('status')).toHaveTextContent('Sin conexión.');
  act(() => { window.dispatchEvent(new Event('online')); });
  expect(screen.queryByText(/Sin conexión/)).toBeNull();
});

it('arranca mostrando el aviso si la app se abre sin internet', () => {
  vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(false);
  render(<ConnectionStatus />);
  expect(screen.getByText(/necesitás internet/)).toBeTruthy();
});
