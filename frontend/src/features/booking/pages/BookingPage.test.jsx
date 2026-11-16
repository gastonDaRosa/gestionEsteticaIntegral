import { afterEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import BookingPage from './BookingPage.jsx';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { getBookingPreview, requestBooking, startMercadoPagoCheckout } from '../../../api/bookingsApi.js';
import { redirectToMercadoPago } from '../../../api/mercadoPagoRedirect.js';

vi.mock('../../../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('../../../api/bookingsApi.js', () => ({
  getBookingPreview: vi.fn(),
  requestBooking: vi.fn(),
  startMercadoPagoCheckout: vi.fn(),
}));
vi.mock('../../../api/mercadoPagoRedirect.js', () => ({ redirectToMercadoPago: vi.fn() }));

const offeringId = '123e4567-e89b-42d3-a456-426614174000';
const path = '/reservar?professionalServiceId=' + offeringId + '&startsAt=2035-06-08T10%3A00%3A00';
const account = { id: 'MAIN', configured: true, bankName: 'BROU', accountHolder: 'Leniza',
  accountType: 'Caja de ahorro', accountNumber: '123', currency: 'UYU' };
// Transferencia y Mercado Pago habilitados; seña de $200 sobre $1.000.
const terms = { paymentMode: 'DEPOSIT', mercadoPagoEnabled: true, mercadoPagoAvailable: true,
  transferEnabled: true, transferAvailable: true, cashEnabled: false, paymentHoldHours: 12,
  approvalHoldHours: 24, version: 3, settingsVersion: 7, accounts: [account] };
const preview = {
  professionalServiceId: offeringId, serviceName: 'Facial', professionalName: 'Leniza',
  startsAt: '2035-06-08T10:00:00', endsAt: '2035-06-08T11:00:00',
  durationMinutes: 60, price: 1000, deposit: 200, paymentConditions: terms,
};
const withTerms = (changes, previewChanges = {}) => ({ ...preview, ...previewChanges,
  paymentConditions: { ...terms, ...changes } });
const result = {
  bookingId: '223e4567-e89b-42d3-a456-426614174000',
  professionalServiceId: offeringId, startsAt: preview.startsAt,
  endsAt: preview.endsAt, agreedPrice: 1000, agreedDeposit: 200,
  heldUntil: '2035-06-07T10:00:00', paymentMethod: 'MERCADO_PAGO',
  status: 'PENDING_PAYMENT', requestedPaymentAmount: 200,
};
afterEach(() => vi.resetAllMocks());

function Detail() {
  const location = useLocation();
  return <p>Detalle {location.pathname} {location.state?.checkoutError || ''}</p>;
}

function renderPage({ authenticated = true, initialPath = path } = {}) {
  useAuth.mockReturnValue({ isAuthenticated: authenticated, endSession: vi.fn() });
  return render(
    <MemoryRouter initialEntries={[initialPath]}>
      <Routes>
        <Route path="/reservar" element={<BookingPage />} />
        <Route path="/mis-turnos/:bookingId" element={<Detail />} />
        <Route path="/ingresar" element={<h1>Ingresar</h1>} />
      </Routes>
    </MemoryRouter>
  );
}

const reserve = () => fireEvent.click(screen.getByRole('button', { name: /^Reservar/ }));

it('sin horario seleccionado no inventa disponibilidad ni permite enviar una reserva', () => {
  renderPage({ initialPath: '/reservar' });
  expect(screen.getByRole('heading', { name: 'Elegí un tratamiento y un horario' })).toBeTruthy();
  expect(screen.queryByRole('button', { name: /^Reservar/ })).toBeNull();
  expect(getBookingPreview).not.toHaveBeenCalled();
});

it('muestra el resumen del servidor y conserva la selección al pedir ingreso', async () => {
  getBookingPreview.mockResolvedValue(preview);
  renderPage({ authenticated: false });
  expect(await screen.findByText('Facial')).toBeTruthy();
  expect(screen.getByText(/con Leniza · 60 minutos/)).toBeTruthy();
  const login = screen.getByRole('link', { name: 'Ingresar para reservar' });
  expect(decodeURIComponent(login.getAttribute('href'))).toContain(path);
  expect(screen.getByRole('radio', { name: /Seña por transferencia/ })).toBeDisabled();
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

it('una sola pregunta de pago combina medio e importe y muestra cuánto se paga ahora', async () => {
  getBookingPreview.mockResolvedValue(preview);
  requestBooking.mockResolvedValue({ ...result, paymentMethod: 'BANK_TRANSFER' });
  vi.stubGlobal('crypto', { randomUUID: () => '323e4567-e89b-42d3-a456-426614174000' });
  renderPage();
  await screen.findByText('Facial');
  expect(screen.getByRole('radio', { name: /Seña por transferencia/ })).toBeChecked();
  expect(screen.getByRole('radio', { name: /Seña con Mercado Pago/ })).not.toBeChecked();
  expect(screen.getByRole('radio', { name: /Total con Mercado Pago/ })).toBeTruthy();
  const bar = screen.getByRole('region', { name: 'Total de la reserva' });
  expect(bar).toHaveTextContent(/200 ahora/);
  expect(bar).toHaveTextContent(/800 el día del turno/);
  expect(screen.getByText(/Tenés 12 horas para pagar/)).toBeTruthy();
  fireEvent.click(screen.getByRole('radio', { name: /Total por transferencia/ }));
  expect(bar).toHaveTextContent(/1\.000 ahora/);
  reserve();
  expect(await screen.findByText('Detalle /mis-turnos/' + result.bookingId)).toBeTruthy();
  expect(requestBooking).toHaveBeenCalledWith(
    { professionalServiceId: offeringId, startsAt: preview.startsAt },
    'BANK_TRANSFER', '323e4567-e89b-42d3-a456-426614174000', 'FULL', 3, 7, 'MAIN');
});

it('con varias cuentas pregunta a cuál transferir y la envía', async () => {
  getBookingPreview.mockResolvedValue(withTerms({ accounts: [account,
    { ...account, id: 'ACCOUNT_1', bankName: 'Itaú', accountNumber: '222' }] }));
  requestBooking.mockResolvedValue({ ...result, paymentMethod: 'BANK_TRANSFER' });
  renderPage();
  await screen.findByText('Facial');
  expect(screen.getByRole('radio', { name: /BROU/ })).toBeChecked();
  fireEvent.click(screen.getByRole('radio', { name: /Itaú/ }));
  reserve();
  await screen.findByText(/Detalle/);
  expect(requestBooking).toHaveBeenCalledWith(expect.anything(), 'BANK_TRANSFER', expect.any(String),
    'DEPOSIT', 3, 7, 'ACCOUNT_1');
});

it('con una sola cuenta no pregunta a cuál transferir', async () => {
  getBookingPreview.mockResolvedValue(preview);
  renderPage();
  await screen.findByText('Facial');
  expect(screen.queryByRole('group', { name: '¿A qué cuenta vas a transferir?' })).toBeNull();
});

it('crea la reserva por la seña con Mercado Pago y abre Checkout Pro', async () => {
  getBookingPreview.mockResolvedValue(withTerms({ transferEnabled: false }));
  requestBooking.mockResolvedValue(result);
  startMercadoPagoCheckout.mockResolvedValue({ checkoutUrl: 'https://www.mercadopago.com.uy/checkout/test' });
  renderPage();
  await screen.findByText('Facial');
  expect(screen.getByRole('radio', { name: /Seña con Mercado Pago/ })).toBeChecked();
  fireEvent.click(screen.getByRole('button', { name: 'Reservar y pagar' }));
  await waitFor(() => expect(redirectToMercadoPago).toHaveBeenCalledWith(
    'https://www.mercadopago.com.uy/checkout/test'));
  expect(requestBooking).toHaveBeenCalledWith(
    { professionalServiceId: offeringId, startsAt: preview.startsAt },
    'MERCADO_PAGO', expect.any(String), 'DEPOSIT', 3, 7, undefined);
  expect(startMercadoPagoCheckout).toHaveBeenCalledWith(result.bookingId);
});

it('si Mercado Pago no abre, lleva al detalle para reintentar sin duplicar la reserva', async () => {
  getBookingPreview.mockResolvedValue(withTerms({ transferEnabled: false }));
  requestBooking.mockResolvedValue(result);
  startMercadoPagoCheckout.mockRejectedValue({ message: 'Mercado Pago no respondió.' });
  renderPage();
  await screen.findByText('Facial');
  fireEvent.click(screen.getByRole('button', { name: 'Reservar y pagar' }));
  expect(await screen.findByText(/Mercado Pago no respondió/)).toHaveTextContent('/mis-turnos/' + result.bookingId);
  expect(requestBooking).toHaveBeenCalledTimes(1);
});

it('oculta Mercado Pago si no está habilitado o no está configurado', async () => {
  getBookingPreview.mockResolvedValue(withTerms({ mercadoPagoAvailable: false }));
  renderPage();
  await screen.findByText('Facial');
  expect(screen.queryByRole('radio', { name: /Mercado Pago/ })).toBeNull();
});

it('un tratamiento gratis se reserva sin anticipo aunque Mercado Pago esté habilitado', async () => {
  getBookingPreview.mockResolvedValue(withTerms({}, { price: 0, deposit: 0 }));
  renderPage();
  await screen.findByText('Facial');
  expect(screen.queryByRole('radio', { name: /Mercado Pago/ })).toBeNull();
  expect(screen.getByRole('radio', { name: /Reservar sin anticipo/ })).toBeChecked();
});

it('con seña cero y pago al asistir habilitado solicita sin pagar', async () => {
  getBookingPreview.mockResolvedValue(withTerms({ cashEnabled: true, version: 2 }, { deposit: 0 }));
  requestBooking.mockResolvedValue({ ...result, paymentMethod: 'NO_UPFRONT', status: 'PENDING_ADMIN_APPROVAL' });
  renderPage();
  await screen.findByText('Facial');
  expect(screen.getByRole('radio', { name: /Pagar al asistir/ })).toBeChecked();
  expect(screen.getByRole('region', { name: 'Total de la reserva' })).toHaveTextContent('Sin pago previo');
  expect(screen.getByText(/La estética tiene 24 horas para responder/)).toBeTruthy();
  reserve();
  await screen.findByText(/Detalle/);
  expect(requestBooking).toHaveBeenCalledWith(expect.anything(), 'NO_UPFRONT', expect.any(String), 'DEPOSIT', 2, 7, undefined);
});

it('con seña cero sin pago al asistir solo ofrece pagar el total', async () => {
  getBookingPreview.mockResolvedValue(withTerms({ mercadoPagoEnabled: false }, { deposit: 0 }));
  renderPage();
  await screen.findByText('Facial');
  expect(screen.queryByRole('radio', { name: /Pagar al asistir/ })).toBeNull();
  expect(screen.getByRole('radio', { name: /Total por transferencia/ })).toBeChecked();
});

it('si cambian las condiciones de pago vuelve a consultar el resumen', async () => {
  getBookingPreview.mockResolvedValue(preview);
  requestBooking.mockRejectedValue({ status: 409, code: 'PAYMENT_CONDITIONS_CHANGED' });
  renderPage();
  await screen.findByText('Facial');
  reserve();
  expect(await screen.findByRole('alert')).toHaveTextContent('Las condiciones de pago cambiaron');
  await waitFor(() => expect(getBookingPreview).toHaveBeenCalledTimes(2));
});

it('al perderse el horario informa el conflicto y retira la acción de envío', async () => {
  getBookingPreview.mockResolvedValue(preview);
  requestBooking.mockRejectedValue({ status: 409, code: 'SLOT_UNAVAILABLE' });
  renderPage();
  await screen.findByText('Facial');
  reserve();
  expect(await screen.findByRole('alert')).toHaveTextContent('Ese horario acaba de ocuparse');
  expect(screen.queryByRole('button', { name: /^Reservar/ })).toBeNull();
});

it('reintenta con la misma clave si no se conoce el resultado del primer envío', async () => {
  getBookingPreview.mockResolvedValue(preview);
  requestBooking.mockRejectedValueOnce(new Error('network')).mockResolvedValueOnce(result);
  vi.stubGlobal('crypto', { randomUUID: () => '423e4567-e89b-42d3-a456-426614174000' });
  renderPage();
  await screen.findByText('Facial');
  reserve();
  expect(await screen.findByRole('alert')).toHaveTextContent('Podés reintentar');
  reserve();
  await waitFor(() => expect(requestBooking).toHaveBeenCalledTimes(2));
  expect(requestBooking.mock.calls[0][2]).toBe(requestBooking.mock.calls[1][2]);
});
