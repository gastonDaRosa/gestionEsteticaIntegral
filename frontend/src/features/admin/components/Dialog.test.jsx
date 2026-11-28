import { fireEvent, render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import Dialog from './Dialog.jsx';

function renderDialog(props) {
  const onClose = vi.fn();
  render(<Dialog title="Editar" onClose={onClose} {...props}>
    <input aria-label="Nombre" data-autofocus />
    <button type="button" data-dialog-dismiss>Cancelar</button>
  </Dialog>);
  return onClose;
}

it('cierra enseguida si no hay cambios', () => {
  const onClose = renderDialog({ dirty: false });
  fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
  expect(onClose).toHaveBeenCalledTimes(1);
});

it('pide confirmar antes de descartar cambios y permite seguir editando', () => {
  const onClose = renderDialog({ dirty: true });

  fireEvent.click(screen.getByRole('button', { name: 'Cerrar' }));
  expect(screen.getByRole('alertdialog')).toHaveTextContent('¿Descartar los cambios?');
  expect(onClose).not.toHaveBeenCalled();
  expect(document.activeElement).toHaveTextContent('Seguir editando');

  fireEvent.click(screen.getByRole('button', { name: 'Seguir editando' }));
  expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
  expect(document.activeElement).toBe(screen.getByLabelText('Nombre'));

  fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
  fireEvent.click(screen.getByRole('button', { name: 'Descartar' }));
  expect(onClose).toHaveBeenCalledTimes(1);
});

it('Escape sobre la confirmación vuelve al formulario sin cerrar', () => {
  const onClose = renderDialog({ dirty: true });
  const dialog = document.querySelector('dialog');
  fireEvent(dialog, new Event('cancel', { cancelable: true }));
  expect(screen.getByRole('alertdialog')).toBeInTheDocument();
  fireEvent(dialog, new Event('cancel', { cancelable: true }));
  expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
  expect(onClose).not.toHaveBeenCalled();
});

it('tocar el fondo cierra, pero no si se apretó dentro de un campo y se soltó afuera', () => {
  const onClose = renderDialog({ dirty: false });
  const dialog = document.querySelector('dialog');

  // Seleccionar texto en el campo y soltar sobre el fondo no debe cerrar.
  fireEvent.pointerDown(screen.getByLabelText('Nombre'));
  fireEvent.click(dialog);
  expect(onClose).not.toHaveBeenCalled();

  fireEvent.pointerDown(dialog);
  fireEvent.click(dialog);
  expect(onClose).toHaveBeenCalledTimes(1);
});
