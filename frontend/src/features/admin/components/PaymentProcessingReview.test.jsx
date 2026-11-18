import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import PaymentProcessingReview from './PaymentProcessingReview.jsx';
import { getPaymentContinuations, getPaymentVerifications, retryPaymentContinuation } from '../../../api/paymentProcessingApi.js';
vi.mock('../../../api/paymentProcessingApi.js', () => ({ getPaymentContinuations: vi.fn(), getPaymentVerifications: vi.fn(), retryPaymentContinuation: vi.fn() }));
const task = { id: 'work-1', bookingId: '12345678-0000-0000-0000-000000000000', orderId: 'ORDER-1',
  status: 'PENDING', amount: 200, currency: 'UYU', attempts: 1, lastError: 'Fallo temporal' };
beforeEach(() => { getPaymentContinuations.mockResolvedValue([task]); getPaymentVerifications.mockResolvedValue([]); });
afterEach(() => { cleanup(); vi.resetAllMocks(); });
it('reintenta solamente la confirmacion pendiente, sin iniciar otro checkout', async () => {
  retryPaymentContinuation.mockResolvedValue({ ...task, status: 'CONFIRMED' });
  render(<PaymentProcessingReview />);
  fireEvent.click(await screen.findByRole('button', { name: 'Reintentar confirmación de 12345678' }));
  expect(await screen.findByText('El turno quedó confirmado.')).toBeTruthy();
  expect(retryPaymentContinuation).toHaveBeenCalledWith('work-1');
  await waitFor(() => expect(getPaymentContinuations).toHaveBeenCalledTimes(2));
});
it('muestra discrepancias y no ofrece confirmar automaticamente casos de revision', async () => {
  getPaymentContinuations.mockResolvedValue([{ ...task, status: 'REVIEW' }]);
  getPaymentVerifications.mockResolvedValue([{ id: 'v-1', result: 'DISCREPANCY', detail: 'No coincide la moneda.',
    orderId: 'ORDER-2', createdAt: '2035-08-01T10:00:00' }]);
  render(<PaymentProcessingReview />);
  expect(await screen.findByText('DISCREPANCY')).toBeTruthy();
  expect(screen.getByText('No coincide la moneda.')).toBeTruthy();
  expect(screen.queryByRole('button', { name: /Reintentar confirmaci/ })).toBeNull();
});
it('informa errores de consulta y permite recargar', async () => {
  getPaymentVerifications.mockRejectedValueOnce(new Error('Sin conexion')).mockResolvedValue([]);
  render(<PaymentProcessingReview />);
  expect(await screen.findByRole('alert')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Actualizar seguimiento' }));
  await waitFor(() => expect(screen.queryByRole('alert')).toBeNull());
});
