import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import PaymentProcessingReview from './PaymentProcessingReview.jsx';
import { getPaymentContinuations, retryPaymentContinuation } from '../../../api/paymentProcessingApi.js';
vi.mock('../../../api/paymentProcessingApi.js', () => ({ getPaymentContinuations: vi.fn(), retryPaymentContinuation: vi.fn() }));
const task = { id: 'work-1', bookingId: '12345678-0000-0000-0000-000000000000', orderId: 'ORDER-1',
  status: 'PENDING', amount: 200, currency: 'UYU', attempts: 1, lastError: 'Fallo temporal' };
beforeEach(() => { getPaymentContinuations.mockResolvedValue([task]); });
afterEach(() => { cleanup(); vi.resetAllMocks(); });
it('reintenta solamente la confirmacion pendiente, sin iniciar otro checkout', async () => {
  retryPaymentContinuation.mockResolvedValue({ ...task, status: 'CONFIRMED' });
  render(<PaymentProcessingReview />);
  fireEvent.click(await screen.findByRole('button', { name: 'Reintentar confirmación de 12345678' }));
  expect(await screen.findByText('El turno quedó confirmado.')).toBeTruthy();
  expect(retryPaymentContinuation).toHaveBeenCalledWith('work-1');
  await waitFor(() => expect(getPaymentContinuations).toHaveBeenCalledTimes(2));
});
it('muestra el turno que requiere coordinación sin detalles técnicos ni acción de confirmación', async () => {
  getPaymentContinuations.mockResolvedValue([{ ...task, status: 'REVIEW' }]);
  render(<PaymentProcessingReview />);
  expect(await screen.findByText('Reserva 12345678: Requiere coordinación')).toBeTruthy();
  expect(screen.queryByText(/ORDER-1|Fallo temporal/)).toBeNull();
  expect(screen.queryByRole('heading', { name: 'Verificaciones que requieren revisión' })).toBeNull();
  expect(screen.queryByRole('button', { name: /Reintentar confirmaci/ })).toBeNull();
});
it('informa errores de consulta y permite recargar', async () => {
  getPaymentContinuations.mockRejectedValueOnce(new Error('Sin conexion')).mockResolvedValue([]);
  render(<PaymentProcessingReview />);
  expect(await screen.findByRole('alert')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Actualizar seguimiento' }));
  await waitFor(() => expect(screen.queryByRole('alert')).toBeNull());
});
