import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import PaymentProcessingReview from './PaymentProcessingReview.jsx';
import { getPaymentContinuations, retryPaymentContinuation } from '../../../api/paymentProcessingApi.js';
vi.mock('../../../api/paymentProcessingApi.js', () => ({ getPaymentContinuations: vi.fn(), retryPaymentContinuation: vi.fn() }));
const task = { id: 'work-1', bookingId: '12345678-0000-0000-0000-000000000000', orderId: 'ORDER-1',
  status: 'PENDING', amount: 200, currency: 'UYU', attempts: 1, lastError: 'Fallo temporal' };
beforeEach(() => { getPaymentContinuations.mockResolvedValue([task]); });
afterEach(() => { cleanup(); vi.useRealTimers(); vi.restoreAllMocks(); vi.resetAllMocks(); });
it('reintenta solamente la confirmacion pendiente, sin iniciar otro checkout', async () => {
  retryPaymentContinuation.mockResolvedValue({ ...task, status: 'CONFIRMED' });
  render(<PaymentProcessingReview />);
  fireEvent.click(await screen.findByRole('button', { name: 'Reintentar confirmación de 12345678' }));
  const dialog = screen.getByRole('dialog', { name: '¿Reintentar la confirmación del turno?' });
  expect(retryPaymentContinuation).not.toHaveBeenCalled();
  fireEvent.click(within(dialog).getByRole('button', { name: 'Reintentar confirmación' }));
  expect(await screen.findByText('El turno quedó confirmado.')).toBeTruthy();
  expect(retryPaymentContinuation).toHaveBeenCalledWith('work-1');
  await waitFor(() => expect(getPaymentContinuations).toHaveBeenCalledTimes(2));
});
it('muestra el turno que requiere coordinación sin detalles técnicos ni acción de confirmación', async () => {
  getPaymentContinuations.mockResolvedValue([{ ...task, status: 'REVIEW' }]);
  render(<PaymentProcessingReview />);
  const card = (await screen.findByRole('heading', { name: 'Reserva 12345678' })).closest('li');
  expect(card).toHaveTextContent('Requiere coordinación');
  expect(screen.queryByText(/ORDER-1|Fallo temporal/)).toBeNull();
  expect(screen.queryByRole('heading', { name: 'Verificaciones que requieren revisión' })).toBeNull();
  expect(screen.queryByRole('button', { name: /Reintentar confirmaci/ })).toBeNull();
});
it('informa errores de consulta y permite recargar', async () => {
  getPaymentContinuations.mockRejectedValueOnce(new Error('Sin conexion')).mockResolvedValue([]);
  render(<PaymentProcessingReview />);
  expect(await screen.findByRole('alert')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Reintentar carga' }));
  expect(await screen.findByText('No hay turnos con pago aprobado para revisar.')).toBeInTheDocument();
  expect(screen.queryByRole('alert')).toBeNull();
  expect(screen.queryByRole('button', { name: 'Turnos anteriores' })).toBeNull();
  expect(screen.queryByRole('button', { name: 'Más turnos' })).toBeNull();
  expect(screen.queryByRole('button', { name: 'Reintentar carga' })).toBeNull();
});

it('actualiza cada cinco segundos en la pestaña visible y al volver a ella', async () => {
  vi.useFakeTimers();
  const visibility = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('visible');
  getPaymentContinuations.mockResolvedValueOnce([task]).mockResolvedValue([]);
  const view = render(<PaymentProcessingReview />);
  await act(async () => {});
  expect(screen.getByText(/Confirmación pendiente/)).toBeInTheDocument();

  await act(async () => { await vi.advanceTimersByTimeAsync(5000); });
  expect(screen.getByText('No hay turnos con pago aprobado para revisar.')).toBeInTheDocument();
  expect(getPaymentContinuations).toHaveBeenCalledTimes(2);

  visibility.mockReturnValue('hidden');
  fireEvent(document, new Event('visibilitychange'));
  await act(async () => { await vi.advanceTimersByTimeAsync(10000); });
  expect(getPaymentContinuations).toHaveBeenCalledTimes(2);

  visibility.mockReturnValue('visible');
  await act(async () => { fireEvent(document, new Event('visibilitychange')); });
  expect(getPaymentContinuations).toHaveBeenCalledTimes(3);

  view.unmount();
  await vi.advanceTimersByTimeAsync(10000);
  expect(getPaymentContinuations).toHaveBeenCalledTimes(3);
});
