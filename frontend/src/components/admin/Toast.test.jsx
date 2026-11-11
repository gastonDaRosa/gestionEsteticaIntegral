import { expect, it, vi } from 'vitest';
import { act, fireEvent, render, screen } from '@testing-library/react';
import Toast from './Toast.jsx';
import { formatTime } from '../../admin/bookingUtils.js';

it('anuncia el aviso y lo cierra solo a los 5 segundos', () => {
  vi.useFakeTimers();
  const onDismiss = vi.fn();
  const view = render(<Toast message="Turno aprobado" onDismiss={onDismiss} />);
  expect(screen.getByRole('status')).toHaveTextContent('Turno aprobado');
  view.rerender(<Toast message="Turno aprobado" onDismiss={() => onDismiss()} />);
  act(() => { vi.advanceTimersByTime(4999); });
  expect(onDismiss).not.toHaveBeenCalled();
  act(() => { vi.advanceTimersByTime(1); });
  expect(onDismiss).toHaveBeenCalledTimes(1);
});

it('se puede cerrar con su botón y no muestra nada sin mensaje', () => {
  const onDismiss = vi.fn();
  const view = render(<Toast message="Guardado" onDismiss={onDismiss} />);
  fireEvent.click(screen.getByRole('button', { name: 'Cerrar aviso' }));
  expect(onDismiss).toHaveBeenCalled();
  view.rerender(<Toast message="" onDismiss={onDismiss} />);
  expect(screen.getByRole('status')).toBeEmptyDOMElement();
});

it('muestra las horas en formato de 24 horas', () => {
  expect(formatTime(new Date(2026, 10, 12, 17, 45))).toBe('17:45');
});
