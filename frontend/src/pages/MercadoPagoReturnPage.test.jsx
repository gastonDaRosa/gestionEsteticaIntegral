import { afterEach, expect, it, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { getMyBooking } from '../api/bookingsApi.js';
import MercadoPagoReturnPage from './MercadoPagoReturnPage.jsx';

vi.mock('../api/bookingsApi.js', () => ({ getMyBooking: vi.fn() }));

afterEach(() => vi.resetAllMocks());

it('no confirma un turno solo por regresar a la URL de pago aprobado', async () => {
  getMyBooking.mockResolvedValue({
    bookingId: '223e4567-e89b-42d3-a456-426614174000',
    paymentMethod: 'MERCADO_PAGO',
    status: 'PENDING_PAYMENT',
  });

  render(<MemoryRouter initialEntries={[
    '/reservas/223e4567-e89b-42d3-a456-426614174000/pago/retorno/aprobado',
  ]}><Routes>
    <Route path="/reservas/:bookingId/pago/retorno/:result" element={<MercadoPagoReturnPage />} />
  </Routes></MemoryRouter>);

  expect(await screen.findByText('Pago en línea pendiente')).toBeTruthy();
  expect(screen.getByText(/El retorno a esta página no confirma el turno/)).toBeTruthy();
  expect(screen.queryByText('Turno confirmado')).toBeNull();
});
