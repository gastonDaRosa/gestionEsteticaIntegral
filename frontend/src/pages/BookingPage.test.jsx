import { afterEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import BookingPage from './BookingPage.jsx';
import { useAuth } from '../auth/AuthContext.jsx';
import { getBookingPreview, requestBooking, startMercadoPagoCheckout } from '../api/bookingsApi.js';
import { redirectToMercadoPago } from '../api/mercadoPagoRedirect.js';

vi.mock('../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('../api/bookingsApi.js', () => ({
  getBookingPreview: vi.fn(),
  requestBooking: vi.fn(),
  startMercadoPagoCheckout: vi.fn(),
  getBankTransferSettings: vi.fn(),
}));
vi.mock('../api/mercadoPagoRedirect.js', () => ({ redirectToMercadoPago: vi.fn() }));

const offeringId = '123e4567-e89b-42d3-a456-426614174000';
const path = '/reservar?professionalServiceId=' + offeringId + '&startsAt=2035-06-08T10%3A00%3A00';
const preview = {
  professionalServiceId: offeringId, serviceName: 'Facial', professionalName: 'Leniza',
  startsAt: '2035-06-08T10:00:00', endsAt: '2035-06-08T11:00:00',
  durationMinutes: 60, price: 1000, deposit: 200,
  paymentConditions: { paymentMode: 'DEPOSIT', mercadoPagoEnabled: true, mercadoPagoAvailable: true,
    transferEnabled: false, transferAvailable: false, cashEnabled: true, version: 3, settingsVersion: 7 },
};
const result = {
  bookingId: '223e4567-e89b-42d3-a456-426614174000',
  professionalServiceId: offeringId, startsAt: preview.startsAt,
  endsAt: preview.endsAt, agreedPrice: 1000, agreedDeposit: 200,
  heldUntil: '2035-06-07T10:00:00', paymentMethod: 'MERCADO_PAGO',
  status: 'PENDING_PAYMENT', requestedPaymentAmount: 200,
};

afterEach(() => vi.resetAllMocks());

function renderPage({ authenticated = true, initialPath = path } = {}) {
  useAuth.mockReturnValue({ isAuthenticated: authenticated, endSession: vi.fn() });
  return render(
    <MemoryRouter initialEntries={[initialPath]}>
      <Routes>
        <Route path="/reservar" element={<BookingPage />} />
        <Route path="/ingresar" element={<h1>Ingresar</h1>} />
      </Routes>
    </MemoryRouter>
  );
}

it('sin horario seleccionado no inventa disponibilidad ni permite enviar una reserva', () => {
  renderPage({ initialPath: '/reservar' });
  expect(screen.getByRole('heading', { name: 'Elegí un tratamiento y un horario' })).toBeTruthy();
  expect(screen.queryByRole('button', { name: /Solicitar este turno|Continuar a Mercado Pago/ })).toBeNull();
  expect(getBookingPreview).not.toHaveBeenCalled();
});

it('muestra el resumen del servidor y conserva la selección al pedir ingreso', async () => {
  getBookingPreview.mockResolvedValue(preview);
  renderPage({ authenticated: false });
  expect(await screen.findByText('Facial')).toBeTruthy();
  expect(screen.getByText('Leniza')).toBeTruthy();
  expect(screen.getByText('60 minutos')).toBeTruthy();
  expect(screen.getAllByText(/1.000,00/).length).toBeGreaterThan(0);
  const login = screen.getByRole('link', { name: 'Ingresar para reservar' });
  expect(login.getAttribute('href')).toContain('returnTo=');
  expect(decodeURIComponent(login.getAttribute('href'))).toContain(path);
  expect(requestBooking).not.toHaveBeenCalled();
});

it('permite reintentar la consulta si falla la red', async () => {
  getBookingPreview.mockRejectedValueOnce(new Error('network')).mockResolvedValueOnce(preview);
  renderPage();
  expect(await screen.findByRole('alert')).toHaveTextContent('No pudimos consultar el turno');
  fireEvent.click(screen.getByRole('button', { name: 'Volver a intentar' }));
  expect(await screen.findByText('Facial')).toBeTruthy();
  expect(getBookingPreview).toHaveBeenCalledTimes(2);
});
it('envía la selección y muestra reserva pendiente, no confirmada', async () => {
  getBookingPreview.mockResolvedValue(preview);
  requestBooking.mockResolvedValue(result);
  vi.stubGlobal('crypto', { randomUUID: () => '323e4567-e89b-42d3-a456-426614174000' });
  renderPage();
  await screen.findByText('Facial');
  fireEvent.click(screen.getByRole('button', { name: /Solicitar este turno|Continuar a Mercado Pago/ }));
  expect(await screen.findByRole('heading', { name: 'Solicitud recibida' })).toBeTruthy();
  expect(screen.getByText(/Todavía no está confirmado/)).toBeTruthy();
  expect(screen.getByText(result.bookingId)).toBeTruthy();
  expect(screen.getByText(/Debés completar el pago en línea/)).toBeTruthy();
  expect(requestBooking).toHaveBeenCalledWith(
    { professionalServiceId: offeringId, startsAt: preview.startsAt },
    'MERCADO_PAGO', '323e4567-e89b-42d3-a456-426614174000', 'DEPOSIT', 3, 7, undefined
  );
});

it('crea la reserva por la seña elegida y abre Checkout Pro', async () => {
  getBookingPreview.mockResolvedValue({ ...preview, paymentConditions: {
    paymentMode: 'DEPOSIT', mercadoPagoEnabled: true, mercadoPagoAvailable: true,
    transferEnabled: false, transferAvailable: true, cashEnabled: false, version: 3,
  } });
  requestBooking.mockResolvedValue({ ...result,
    paymentMethod: 'MERCADO_PAGO', status: 'PENDING_PAYMENT' });
  startMercadoPagoCheckout.mockResolvedValue({
    checkoutUrl: 'https://www.mercadopago.com.uy/checkout/test',
  });
  renderPage();
  await screen.findByText('Facial');
  expect(screen.getByRole('radio', { name: /Mercado Pago/ })).toBeChecked();
  expect(screen.getByText(/pago del importe elegido/)).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Continuar a Mercado Pago' }));
  await waitFor(() => expect(redirectToMercadoPago).toHaveBeenCalledWith(
    'https://www.mercadopago.com.uy/checkout/test'));
  expect(requestBooking).toHaveBeenCalledWith(
    { professionalServiceId: offeringId, startsAt: preview.startsAt },
    'MERCADO_PAGO', expect.any(String), 'DEPOSIT', 3, undefined, undefined);
  expect(startMercadoPagoCheckout).toHaveBeenCalledWith(result.bookingId);
  expect(screen.getByText(/Todavía no está confirmado/)).toBeTruthy();
});

it('oculta Mercado Pago aunque el precio sea positivo si no está habilitado para el tratamiento', async () => {
  getBookingPreview.mockResolvedValue({ ...preview, paymentConditions: {
    mercadoPagoEnabled: false, mercadoPagoAvailable: true, transferEnabled: false, transferAvailable: false,
  } });
  renderPage();
  await screen.findByText('Facial');
  expect(screen.queryByRole('radio', { name: /Mercado Pago/ })).toBeNull();
});

it('oculta Mercado Pago para precio cero aunque esté habilitado y configurado', async () => {
  getBookingPreview.mockResolvedValue({ ...preview, price: 0, deposit: 0, paymentConditions: {
    mercadoPagoEnabled: true, mercadoPagoAvailable: true, transferEnabled: false, transferAvailable: false,
  } });
  renderPage();
  await screen.findByText('Facial');
  expect(screen.queryByRole('radio', { name: /Mercado Pago/ })).toBeNull();
});

it('permite elegir el total y respeta los medios habilitados', async () => {
  getBookingPreview.mockResolvedValue({ ...preview, deposit: 0, paymentConditions: {
    paymentMode: 'DEPOSIT', cashEnabled: true, transferEnabled: false, mercadoPagoEnabled: true, mercadoPagoAvailable: true, version: 4,
  } });
  requestBooking.mockResolvedValue({ ...result, requestedPaymentAmount: 1000 });
  renderPage();
  await screen.findByText('Facial');
  expect(screen.queryByRole('radio', { name: /Transferencia bancaria/ })).toBeNull();
  fireEvent.click(screen.getByRole('radio', { name: /Pagar total/ }));
  fireEvent.click(screen.getByRole('button', { name: /Solicitar este turno|Continuar a Mercado Pago/ }));
  await screen.findByRole('heading', { name: 'Solicitud recibida' });
  expect(requestBooking).toHaveBeenCalledWith(expect.anything(), 'MERCADO_PAGO', expect.any(String), 'FULL', 4, undefined, undefined);
});

it('con seña cero solicita sin pagar y queda pendiente de aprobación administrativa', async () => {
  getBookingPreview.mockResolvedValue({ ...preview, deposit: 0, paymentConditions: {
    paymentMode: 'DEPOSIT', cashEnabled: true, transferEnabled: false, version: 2,
  } });
  requestBooking.mockResolvedValue({ ...result, agreedDeposit: 0, requestedPaymentAmount: 0,
    paymentMethod: 'NO_UPFRONT', status: 'PENDING_ADMIN_APPROVAL' });
  renderPage();
  await screen.findByText('Facial');
  expect(screen.getByRole('radio', { name: /Pagar al asistir/ })).toBeChecked();
  fireEvent.click(screen.getByRole('button', { name: /Solicitar este turno|Continuar a Mercado Pago/ }));
  await screen.findByRole('heading', { name: 'Solicitud recibida' });
  expect(screen.getByRole('heading', { name: 'Pendiente de aprobación administrativa' })).toBeTruthy();
  expect(requestBooking).toHaveBeenCalledWith(expect.anything(), 'NO_UPFRONT', expect.any(String), 'DEPOSIT', 2, undefined, undefined);
});

it('pago total no ofrece la opción de pagar seña', async () => {
  getBookingPreview.mockResolvedValue({ ...preview, deposit: 1000, paymentConditions: {
    paymentMode: 'FULL_PAYMENT', cashEnabled: true, transferEnabled: false, version: 5,
  } });
  renderPage();
  await screen.findByText('Facial');
  expect(screen.queryByRole('radio', { name: /Pagar seña/ })).toBeNull();
  expect(screen.getByRole('radio', { name: /Pagar total/ })).toBeChecked();
});

it('envía la cuenta seleccionada y la versión global con el importe elegido', async () => {
  getBookingPreview.mockResolvedValue({ ...preview, paymentConditions: {
    paymentMode: 'DEPOSIT', transferEnabled: true, transferAvailable: true, settingsVersion: 8, version: 4,
    paymentHoldHours: 6, approvalHoldHours: 30,
    accounts: [
      { id: 'MAIN', configured: true, bankName: 'Banco A', accountNumber: '111' },
      { id: 'ACCOUNT_1', configured: true, bankName: 'Banco B', accountNumber: '222' },
    ],
  } });
  requestBooking.mockResolvedValue({ ...result, paymentMethod: 'BANK_TRANSFER' });
  renderPage();
  const select = await screen.findByRole('combobox', { name: 'Cuenta para transferir' });
  fireEvent.change(select, { target: { value: 'ACCOUNT_1' } });
  await screen.findByText('Banco B');
  expect(screen.getByText(/Plazos: 6 horas/)).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Solicitar este turno' }));
  await screen.findByRole('heading', { name: 'Solicitud recibida' });
  expect(requestBooking).toHaveBeenCalledWith(expect.anything(), 'BANK_TRANSFER', expect.any(String),
    'DEPOSIT', 4, 8, 'ACCOUNT_1');
});

it('al perderse el horario informa el conflicto y retira la acción de envío', async () => {
  getBookingPreview.mockResolvedValue(preview);
  requestBooking.mockRejectedValue({ status: 409, code: 'SLOT_UNAVAILABLE' });
  renderPage();
  await screen.findByText('Facial');
  fireEvent.click(screen.getByRole('button', { name: /Solicitar este turno|Continuar a Mercado Pago/ }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Ese horario acaba de ocuparse');
  expect(screen.queryByRole('button', { name: /Solicitar este turno|Continuar a Mercado Pago/ })).toBeNull();
});

it('reintenta con la misma clave si no se conoce el resultado del primer envío', async () => {
  getBookingPreview.mockResolvedValue(preview);
  requestBooking.mockRejectedValueOnce(new Error('network')).mockResolvedValueOnce(result);
  vi.stubGlobal('crypto', { randomUUID: () => '423e4567-e89b-42d3-a456-426614174000' });
  renderPage();
  await screen.findByText('Facial');
  fireEvent.click(screen.getByRole('button', { name: /Solicitar este turno|Continuar a Mercado Pago/ }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Podés reintentar');
  fireEvent.click(screen.getByRole('button', { name: /Solicitar este turno|Continuar a Mercado Pago/ }));
  await waitFor(() => expect(requestBooking).toHaveBeenCalledTimes(2));
  expect(requestBooking.mock.calls[0][2]).toBe(requestBooking.mock.calls[1][2]);
});
