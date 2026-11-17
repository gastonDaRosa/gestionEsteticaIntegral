import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import OnlinePaymentPanel from './OnlinePaymentPanel.jsx';
import { getOnlinePaymentAttempts, startMercadoPagoCheckout } from '../../../api/bookingsApi.js';
import { redirectToMercadoPago } from '../../../api/mercadoPagoRedirect.js';

vi.mock('../../../api/bookingsApi.js', () => ({ getOnlinePaymentAttempts: vi.fn(), startMercadoPagoCheckout: vi.fn() }));
vi.mock('../../../api/mercadoPagoRedirect.js', () => ({ redirectToMercadoPago: vi.fn() }));
const now = new Date('2035-06-07T09:00:00').getTime();
const booking = { bookingId: 'booking-1', serviceName: 'Facial', status: 'PENDING_PAYMENT',
  heldUntil: '2035-06-07T10:00:00', requestedPaymentAmount: 200, agreedPrice: 1000 };
const attempt = { attemptId: 'attempt-1', status: 'REJECTED', amount: 200, currency: 'UYU',
  concept: 'Facial', createdAt: '2035-06-07T08:50:00', detail: 'Rechazo verificado' };
const history = { bookingId: booking.bookingId, amount: 200, currency: 'UYU', canContinue: true, attempts: [] };
const onUpdated = vi.fn().mockResolvedValue(undefined);
function open() { render(<OnlinePaymentPanel booking={booking} now={now} onUpdated={onUpdated} />); }
beforeEach(() => { getOnlinePaymentAttempts.mockResolvedValue(history); onUpdated.mockResolvedValue(undefined); });
afterEach(() => { cleanup(); vi.resetAllMocks(); });

it('muestra el historial y permite un nuevo intento solo cuando lo autoriza el backend', async () => {
  getOnlinePaymentAttempts.mockResolvedValue({ ...history, attempts: [attempt] });
  startMercadoPagoCheckout.mockResolvedValue({ checkoutUrl: 'https://www.mercadopago.com.uy/checkout/new' });
  open();
  fireEvent.click(await screen.findByRole('button', { name: 'Volver a intentar el pago' }));
  await waitFor(() => expect(redirectToMercadoPago).toHaveBeenCalledWith('https://www.mercadopago.com.uy/checkout/new'));
  expect(startMercadoPagoCheckout).toHaveBeenCalledTimes(1);
  expect(screen.getByRole('list', { name: 'Intentos de pago' })).toHaveTextContent('Intento rechazado');
});

it('bloquea el pago en procesamiento y permite consultar su estado', async () => {
  getOnlinePaymentAttempts.mockResolvedValue({ ...history, canContinue: false, attempts: [{ ...attempt, status: 'PROCESSING' }] });
  open();
  expect(await screen.findByText('Pago en procesamiento')).toBeTruthy();
  expect(screen.queryByRole('button', { name: /Pagar|Continuar|Recuperar|Volver a intentar/ })).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Actualizar estado del pago' }));
  await waitFor(() => expect(getOnlinePaymentAttempts).toHaveBeenCalledTimes(2));
  expect(startMercadoPagoCheckout).not.toHaveBeenCalled();
});

it('recupera un resultado desconocido y conserva visible el intento', async () => {
  getOnlinePaymentAttempts.mockResolvedValue({ ...history, attempts: [{ ...attempt, status: 'OUTCOME_UNKNOWN' }] });
  startMercadoPagoCheckout.mockRejectedValue(new Error('El proveedor no responde'));
  open();
  fireEvent.click(await screen.findByRole('button', { name: 'Recuperar intento de pago' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('El proveedor no responde');
  expect(screen.getByText(/no inicia otro cobro/)).toBeTruthy();
  expect(redirectToMercadoPago).not.toHaveBeenCalled();
});

it('si no puede consultar el estado no ofrece iniciar otro pago', async () => {
  getOnlinePaymentAttempts.mockRejectedValue(new Error('Sin conexion'));
  open();
  expect(await screen.findByRole('alert')).toHaveTextContent('No pudimos consultar');
  expect(screen.queryByRole('button', { name: 'Pagar con Mercado Pago' })).toBeNull();
});

it('el plazo local vencido impide pagar incluso con una respuesta anterior habilitada', async () => {
  render(<OnlinePaymentPanel booking={booking} now={now + 7200000} onUpdated={onUpdated} />);
  await screen.findByText(/Venció el plazo/);
  expect(screen.queryByRole('button', { name: 'Pagar con Mercado Pago' })).toBeNull();
});
