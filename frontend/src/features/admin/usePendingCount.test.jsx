import { afterEach, expect, it, vi } from 'vitest';
import { cleanup, renderHook, waitFor } from '@testing-library/react';
import usePendingCount from './usePendingCount.js';
import { getLatePaymentIncidents, getStaffBookings } from '../../api/bookingsApi.js';
import { getBookingRefunds } from '../../api/bookingCancellationApi.js';
import { getPaymentContinuations } from '../../api/paymentProcessingApi.js';

vi.mock('../../api/bookingsApi.js', () => ({ getStaffBookings: vi.fn(), getLatePaymentIncidents: vi.fn() }));
vi.mock('../../api/bookingCancellationApi.js', () => ({ getBookingRefunds: vi.fn() }));
vi.mock('../../api/paymentProcessingApi.js', () => ({ getPaymentContinuations: vi.fn() }));

afterEach(() => { cleanup(); vi.resetAllMocks(); });

const bookings = [
  { id: 'a', status: 'PENDING_CASH_APPROVAL' },
  { id: 'b', status: 'PENDING_ADMIN_APPROVAL' },
  { id: 'c', status: 'CONFIRMED' },
];

it('para la administradora suma turnos por aprobar, pagos a revisar y devoluciones', async () => {
  getStaffBookings.mockResolvedValue(bookings);
  getPaymentContinuations.mockResolvedValue([{ id: 'p1' }]);
  getLatePaymentIncidents.mockResolvedValue([{ id: 'i1' }, { id: 'i2' }]);
  getBookingRefunds.mockResolvedValue([{ id: 'r1' }]);
  const { result } = renderHook(() => usePendingCount(true, true));
  await waitFor(() => expect(result.current[0]).toBe(6));
});

it('si falla una de las consultas de pagos, esa parte no suma', async () => {
  getStaffBookings.mockResolvedValue(bookings);
  getPaymentContinuations.mockRejectedValue(new Error('caído'));
  getLatePaymentIncidents.mockResolvedValue([]);
  getBookingRefunds.mockResolvedValue([{ id: 'r1' }]);
  const { result } = renderHook(() => usePendingCount(true, true));
  await waitFor(() => expect(result.current[0]).toBe(3));
});

it('para el personal cuenta solo sus turnos y no consulta pagos', async () => {
  getStaffBookings.mockResolvedValue(bookings);
  const { result } = renderHook(() => usePendingCount(true, false));
  await waitFor(() => expect(result.current[0]).toBe(1));
  expect(getPaymentContinuations).not.toHaveBeenCalled();
  expect(getBookingRefunds).not.toHaveBeenCalled();
});

it('sin la lista de turnos no muestra contador', async () => {
  getStaffBookings.mockRejectedValue(new Error('caído'));
  getPaymentContinuations.mockResolvedValue([{ id: 'p1' }]);
  getLatePaymentIncidents.mockResolvedValue([]);
  getBookingRefunds.mockResolvedValue([]);
  const { result } = renderHook(() => usePendingCount(true, true));
  await waitFor(() => expect(getStaffBookings).toHaveBeenCalled());
  expect(result.current[0]).toBeNull();
});
