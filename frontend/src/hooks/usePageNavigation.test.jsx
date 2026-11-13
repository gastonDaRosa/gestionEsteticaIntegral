import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Link, Route, Routes } from 'react-router-dom';
import { expect, it, vi } from 'vitest';
import usePageNavigation from './usePageNavigation.js';

function Layout() {
  const main = usePageNavigation();
  return <>
    <header><Link to="/mi-cuenta">Inicio</Link></header>
    <main ref={main} tabIndex={-1}><Routes>
      <Route path="/mis-turnos" element={<h1>Mis turnos</h1>} />
      <Route path="/mi-cuenta" element={<h1>Mi cuenta</h1>} />
    </Routes></main>
  </>;
}

it('al cambiar de página lleva el foco al contenido sin desplazar y ocultar el encabezado', () => {
  const scrollTo = vi.spyOn(window, 'scrollTo').mockImplementation(() => {});
  const focus = vi.spyOn(HTMLElement.prototype, 'focus');
  render(<MemoryRouter initialEntries={['/mis-turnos']}><Layout /></MemoryRouter>);
  fireEvent.click(screen.getByRole('link', { name: 'Inicio' }));
  expect(screen.getByRole('heading', { name: 'Mi cuenta' })).toBeTruthy();
  expect(scrollTo).toHaveBeenCalledWith(0, 0);
  expect(focus).toHaveBeenCalledWith({ preventScroll: true });
  expect(document.activeElement.tagName).toBe('MAIN');
  scrollTo.mockRestore();
  focus.mockRestore();
});
