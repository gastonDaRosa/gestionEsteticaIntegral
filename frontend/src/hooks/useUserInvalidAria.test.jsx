import { render, screen, fireEvent } from '@testing-library/react';
import { useRef } from 'react';
import { expect, it } from 'vitest';
import useUserInvalidAria from './useUserInvalidAria.js';

function Form() {
  const root = useRef(null);
  useUserInvalidAria(root);
  return <div ref={root}>
    <form aria-label="Prueba">
      <label>Nombre<input required /></label>
      <label>Motivo<input aria-invalid="true" /></label>
    </form>
  </div>;
}

it('marca aria-invalid cuando el navegador rechaza el campo al enviar y lo limpia al corregirlo', () => {
  render(<Form />);
  const name = screen.getByLabelText('Nombre');
  expect(name.hasAttribute('aria-invalid')).toBe(false);

  screen.getByRole('form', { name: 'Prueba' }).checkValidity();
  expect(name.getAttribute('aria-invalid')).toBe('true');

  name.matches = (selector) => selector !== ':user-invalid' && HTMLElement.prototype.matches.call(name, selector);
  fireEvent.input(name, { target: { value: 'Ana' } });
  expect(name.getAttribute('aria-invalid')).toBe('false');
  // Un error que puso el componente (por ejemplo, del servidor) no se toca.
  expect(screen.getByLabelText('Motivo').getAttribute('aria-invalid')).toBe('true');
});
