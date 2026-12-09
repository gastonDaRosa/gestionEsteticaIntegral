import { act, cleanup, render, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { getMyBooking } from '../../../api/bookingsApi.js';
import MercadoPagoReturnPage from './MercadoPagoReturnPage.jsx';

vi.mock('../../../api/bookingsApi.js', () => ({ getMyBooking: vi.fn() }));

const bookingId = '223e4567-e89b-42d3-a456-426614174000';
const pending = {
  bookingId,
  serviceName: 'Depilación',
  professionalName: 'Leniza',
  startsAt: '2035-06-08T10:00:00',
  agreedPrice: 1250,
  paymentMethod: 'MERCADO_PAGO',
  paymentStatus: 'PENDING',
  status: 'PENDING_PAYMENT',
};
const confirmed = {
  ...pending,
  paymentStatus: 'APPROVED',
  status: 'CONFIRMED',
};
const expiredAwaitingWebhook = {
  ...pending,
  status: 'EXPIRED',
};

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
  vi.useRealTimers();
});
function renderReturn(result = 'aprobado', query = '') {
  return render(<MemoryRouter initialEntries={[
    `/reservas/${bookingId}/pago/retorno/${result}${query}`,
  ]}><Routes>
    <Route path="/reservas/:bookingId/pago/retorno/:result" element={<MercadoPagoReturnPage />} />
    <Route path="/ingresar" element={<h1>Ingresar</h1>} />
  </Routes></MemoryRouter>);
}

it('no confirma un turno solo por regresar a la URL de pago aprobado', async () => {
  getMyBooking.mockResolvedValue(pending);
  renderReturn('aprobado', '?status=approved&payment_id=no-confiable');

  expect(await screen.findByText('Pago en línea pendiente')).toBeTruthy();
  expect(screen.getByText(/no confirma el turno por sí solo/)).toBeTruthy();
  expect(screen.getByRole('heading', { name: 'Estamos verificando tu pago' })).toBeTruthy();
  expect(screen.queryByRole('heading', { name: 'Turno confirmado' })).toBeNull();
});

it('muestra el detalle y detiene la consulta al recibir un estado definitivo', async () => {
  vi.useFakeTimers();
  getMyBooking.mockResolvedValue(confirmed);
  renderReturn();

  await act(async () => { await Promise.resolve(); });
  expect(screen.getByRole('heading', { name: 'Turno confirmado' })).toBeTruthy();
  expect(screen.getByText('Depilación')).toBeTruthy();
  expect(screen.getByText('$ 1.250,00')).toBeTruthy();
  expect(screen.getByText('223E4567')).toBeTruthy();
  expect(screen.queryByText(bookingId)).toBeNull();

  await act(async () => { await vi.advanceTimersByTimeAsync(5000); });
  expect(getMyBooking).toHaveBeenCalledTimes(1);
});

it('reconsulta cada 2,5 segundos hasta que el webhook confirma la reserva', async () => {
  vi.useFakeTimers();
  getMyBooking.mockResolvedValueOnce(pending).mockResolvedValueOnce(confirmed);
  renderReturn();

  await act(async () => { await Promise.resolve(); });
  expect(screen.getByText('Pago en línea pendiente')).toBeTruthy();

  await act(async () => { await vi.advanceTimersByTimeAsync(2500); });
  expect(screen.getByRole('heading', { name: 'Turno confirmado' })).toBeTruthy();
  expect(getMyBooking).toHaveBeenCalledTimes(2);
});

it('continúa verificando un hold vencido mientras el pago de Mercado Pago siga pendiente', async () => {
  vi.useFakeTimers();
  getMyBooking.mockResolvedValueOnce(expiredAwaitingWebhook).mockResolvedValueOnce(confirmed);
  renderReturn();

  await act(async () => { await Promise.resolve(); });
  expect(screen.getByRole('heading', { name: 'Estamos verificando tu pago' })).toBeTruthy();

  await act(async () => { await vi.advanceTimersByTimeAsync(2500); });
  expect(screen.getByRole('heading', { name: 'Turno confirmado' })).toBeTruthy();
  expect(getMyBooking).toHaveBeenCalledTimes(2);
});

it('informa que continúa en verificación al finalizar el tiempo limitado', async () => {
  vi.useFakeTimers();
  getMyBooking.mockResolvedValue(pending);
  renderReturn('pendiente');

  await act(async () => { await Promise.resolve(); });
  await act(async () => { await vi.advanceTimersByTimeAsync(25000); });

  expect(screen.getByText(/El pago continúa en verificación/)).toBeTruthy();
  expect(getMyBooking).toHaveBeenCalledTimes(11);
});

it('muestra un error temporal y vuelve a consultar sin cambiar el estado por la URL', async () => {
  vi.useFakeTimers();
  getMyBooking.mockRejectedValueOnce({ status: 503 }).mockResolvedValueOnce(confirmed);
  renderReturn();

  await act(async () => { await Promise.resolve(); });
  expect(screen.getByRole('alert').textContent).toMatch(/Volveremos a intentarlo/);

  await act(async () => { await vi.advanceTimersByTimeAsync(2500); });
  expect(screen.getByRole('heading', { name: 'Turno confirmado' })).toBeTruthy();
});

it('si la sesión vence redirige al ingreso conservando el retorno', async () => {
  getMyBooking.mockRejectedValue({ status: 401 });
  renderReturn();

  expect(await screen.findByRole('heading', { name: 'Ingresar' })).toBeTruthy();
});

it('muestra el importe elegido (la seña) y no el precio completo', async () => {
  getMyBooking.mockResolvedValue({ ...confirmed, agreedPrice: 1800, requestedPaymentAmount: 500 });
  renderReturn();
  expect(await screen.findByText('$ 500,00')).toBeTruthy();
  expect(screen.getByText('Pagaste')).toBeTruthy();
});

it('conserva el pago aprobado y consulta la continuacion sin presentarla como un nuevo cobro', async () => {
  vi.useFakeTimers();
  getMyBooking.mockResolvedValueOnce({ ...pending, paymentStatus: 'APPROVED', paymentContinuationStatus: 'PENDING' })
    .mockResolvedValueOnce({ ...confirmed, paymentContinuationStatus: 'CONFIRMED' });
  renderReturn();
  await act(async () => { await Promise.resolve(); });
  expect(screen.getByRole('heading', { name: 'Pago aprobado, turno pendiente' })).toBeTruthy();
  expect(screen.getByText(/no vuelvas a pagar/)).toBeTruthy();
  await act(async () => { await vi.advanceTimersByTimeAsync(2500); });
  expect(screen.getByRole('heading', { name: 'Turno confirmado' })).toBeTruthy();
  expect(getMyBooking).toHaveBeenCalledTimes(2);
});
