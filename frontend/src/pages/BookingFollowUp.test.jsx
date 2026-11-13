import { afterEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import MyBookingsPage from './MyBookingsPage.jsx';
import BookingDetailsPage from './BookingDetailsPage.jsx';
import { getMyBooking, getMyBookings, uploadTransferProof } from '../api/bookingsApi.js';

vi.mock('../api/bookingsApi.js', () => ({
  getMyBookings: vi.fn(),
  getMyBooking: vi.fn(),
  getBankTransferSettings: vi.fn(),
  uploadTransferProof: vi.fn(),
  startMercadoPagoCheckout: vi.fn(),
}));

const bookingId = '223e4567-e89b-42d3-a456-426614174000';
const booking = {
  bookingId, serviceName: 'Depilación', professionalName: 'Leniza',
  startsAt: '2035-06-08T10:00:00', endsAt: '2035-06-08T11:00:00',
  heldUntil: '2035-06-07T10:00:00', agreedPrice: 1000, agreedDeposit: 200,
  paymentMethod: 'BANK_TRANSFER', status: 'PENDING_PAYMENT',
  transferDetails: {
    bankName: 'Banco de prueba', accountHolder: 'Leniza Acuña',
    accountType: 'Caja de ahorro', accountNumber: '12345', currency: 'UYU', instructions: '',
  },
};

afterEach(() => vi.resetAllMocks());

it('permite abrir una reserva propia y presentar su comprobante sin confirmar el pago', async () => {
  getMyBookings.mockResolvedValue([booking]);
  getMyBooking.mockResolvedValueOnce(booking).mockResolvedValueOnce({
    ...booking, status: 'PENDING_TRANSFER_VALIDATION',
  });
  uploadTransferProof.mockResolvedValue({ proofId: '323e4567-e89b-42d3-a456-426614174000' });

  render(<MemoryRouter initialEntries={['/mis-turnos']}><Routes>
    <Route path="/mis-turnos" element={<MyBookingsPage />} />
    <Route path="/mis-turnos/:bookingId" element={<BookingDetailsPage />} />
  </Routes></MemoryRouter>);

  expect(await screen.findByText('Depilación')).toBeTruthy();
  fireEvent.click(screen.getByRole('link', { name: 'Ver detalle' }));
  expect(await screen.findByRole('heading', { name: 'Pendiente de comprobante' })).toBeTruthy();
  expect(screen.getByText('Banco de prueba')).toBeTruthy();

  const file = new File(['%PDF-1.4'], 'comprobante.pdf', { type: 'application/pdf' });
  fireEvent.change(screen.getByLabelText(/Comprobante de transferencia/), {
    target: { files: [file] },
  });
  fireEvent.click(screen.getByRole('button', { name: 'Enviar comprobante' }));
  expect(await screen.findByRole('heading', { name: 'Transferencia en revisión' })).toBeTruthy();
  expect(uploadTransferProof).toHaveBeenCalledWith(bookingId, file);
  expect(screen.queryByRole('button', { name: 'Enviar comprobante' })).toBeNull();
});

it.each([
  ['PAYMENT_REJECTED', 'REJECTED', 'Pago rechazado'],
  ['EXPIRED', 'APPROVED_BUT_BLOCKED', 'Pago aprobado, turno no disponible'],
])('muestra el estado %s en Mis turnos y en el detalle', async (status, paymentStatus, title) => {
  const current = { ...booking, paymentMethod: 'MERCADO_PAGO', transferDetails: null,
    status, paymentStatus, paymentStatusReason: 'Requiere revisión' };
  getMyBookings.mockResolvedValue([current]);
  getMyBooking.mockResolvedValue(current);

  render(<MemoryRouter initialEntries={['/mis-turnos']}><Routes>
    <Route path="/mis-turnos" element={<MyBookingsPage />} />
    <Route path="/mis-turnos/:bookingId" element={<BookingDetailsPage />} />
  </Routes></MemoryRouter>);

  expect(await screen.findByText(title)).toBeTruthy();
  fireEvent.click(screen.getByRole('link', { name: 'Ver detalle' }));
  expect(await screen.findByRole('heading', { name: title })).toBeTruthy();
  expect(screen.queryByRole('button', { name: 'Pagar con Mercado Pago' })).toBeNull();
});
