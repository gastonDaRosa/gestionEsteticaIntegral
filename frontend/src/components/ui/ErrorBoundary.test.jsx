import { expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { Link, MemoryRouter, Route, Routes } from 'react-router-dom';
import ErrorBoundary from './ErrorBoundary.jsx';

let shouldFail = true;
function Fragile() {
  if (shouldFail) throw new Error('dato inesperado');
  return <h1>Pantalla recuperada</h1>;
}

it('muestra una salida en lugar de una pantalla en blanco y permite reintentar', () => {
  vi.spyOn(console, 'error').mockImplementation(() => {});
  shouldFail = true;
  render(<MemoryRouter><ErrorBoundary><Fragile /></ErrorBoundary></MemoryRouter>);
  expect(screen.getByRole('heading', { name: 'Algo salió mal' })).toBeTruthy();
  expect(screen.getByRole('link', { name: 'Ir al inicio' }).getAttribute('href')).toBe('/');
  shouldFail = false;
  fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }));
  expect(screen.getByRole('heading', { name: 'Pantalla recuperada' })).toBeTruthy();
});

it('se reinicia al navegar a otra ruta sin perder la navegación', () => {
  vi.spyOn(console, 'error').mockImplementation(() => {});
  shouldFail = true;
  render(<MemoryRouter initialEntries={['/roto']}>
    <nav><Link to="/sano">Otra sección</Link></nav>
    <ErrorBoundary inline>
      <Routes>
        <Route path="/roto" element={<Fragile />} />
        <Route path="/sano" element={<h1>Sección sana</h1>} />
      </Routes>
    </ErrorBoundary>
  </MemoryRouter>);
  expect(screen.getByRole('alert').tagName).toBe('SECTION');
  fireEvent.click(screen.getByRole('link', { name: 'Otra sección' }));
  expect(screen.getByRole('heading', { name: 'Sección sana' })).toBeTruthy();
});
