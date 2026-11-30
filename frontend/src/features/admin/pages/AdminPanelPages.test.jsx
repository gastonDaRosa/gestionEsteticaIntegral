import { beforeEach, afterEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom';
import AdminPendingPage from './AdminPendingPage.jsx';
import AdminHomePage from './AdminHomePage.jsx';
import AdminPaymentsPage from './AdminPaymentsPage.jsx';
import { getBookingRefunds, recordBookingRefund } from '../../../api/bookingCancellationApi.js';
import { getPaymentContinuations } from '../../../api/paymentProcessingApi.js';
import { useAuth } from '../../../auth/AuthContext.jsx';
import {
  approveCashBooking, approveWithoutUpfrontBooking, approveTransfer, getLatePaymentIncidents, getPaymentSettings, getStaffBookings,
  rejectCashBooking, rejectTransfer,
  savePaymentSettings,
} from '../../../api/bookingsApi.js';
import { adminNavigation } from '../adminNavigation.js';

vi.mock('../../../api/bookingCancellationApi.js', () => ({
  getBookingRefunds: vi.fn(), recordBookingRefund: vi.fn(),
}));
vi.mock('../../../api/paymentProcessingApi.js', () => ({
  getPaymentContinuations: vi.fn().mockResolvedValue([]),
  retryPaymentContinuation: vi.fn(),
}));
vi.mock('../../../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('../../../api/bookingsApi.js', () => ({
  approveCashBooking: vi.fn(), approveWithoutUpfrontBooking: vi.fn(), approveTransfer: vi.fn(), rejectCashBooking: vi.fn(), rejectTransfer: vi.fn(),
  getStaffBookings: vi.fn(), fetchTransferProof: vi.fn(), proofFileName: vi.fn(),
  getPaymentSettings: vi.fn(), savePaymentSettings: vi.fn(), getLatePaymentIncidents: vi.fn(),
}));

beforeEach(() => {
  getPaymentContinuations.mockResolvedValue([]);
  getBookingRefunds.mockResolvedValue([]);
  getLatePaymentIncidents.mockResolvedValue([]);
});

it('Pendientes reúne los pagos tardíos en la pestaña Pagos, con WhatsApp de la clienta', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  getStaffBookings.mockResolvedValue([]);
  getLatePaymentIncidents.mockResolvedValue([{ id: 'incident-1', bookingId: 'abcdef12-0000-0000-0000-000000000000',
    clientName: 'Cliente Uno', clientPhone: '+59899123456', serviceName: 'Depilación',
    amount: 1000, reason: 'Horario ocupado' }]);
  renderInPanel(<AdminPendingPage />);

  fireEvent.click(await screen.findByRole('tab', { name: 'Pagos 1' }));
  const late = screen.getByRole('region', { name: 'Pagos tardíos por resolver' });
  expect(within(late).getByText('Horario ocupado')).toBeTruthy();
  expect(within(late).getByText(/Contacto: \+59899123456/)).toBeTruthy();
  expect(within(late).getByRole('link', { name: 'Escribir por WhatsApp' }).getAttribute('href'))
    .toBe('https://wa.me/59899123456');
});
afterEach(() => vi.resetAllMocks());

const inHours = (hours) => new Date(Date.now() + hours * 3600000).toISOString();
const cash = {
  bookingId: 'cash-1', professionalId: 'a', professionalName: 'Leniza', clientName: 'Ana Pérez',
  serviceName: 'Facial', startsAt: inHours(48), endsAt: inHours(49), heldUntil: inHours(5),
  status: 'PENDING_CASH_APPROVAL', paymentMethod: 'CASH',
};
const transfer = {
  ...cash, bookingId: 'transfer-1', clientName: 'Bea Gómez', heldUntil: inHours(1),
  status: 'PENDING_TRANSFER_VALIDATION', paymentMethod: 'BANK_TRANSFER', proofId: 'proof-1',
};

function renderInPanel(page, refreshPending = vi.fn()) {
  render(<MemoryRouter initialEntries={['/admin/x']}><Routes>
    <Route path="/admin" element={<Outlet context={{ refreshPending }} />}>
      <Route path="x" element={page} />
    </Route>
  </Routes></MemoryRouter>);
  return refreshPending;
}

it('Pendientes ordena por plazo y aprueba con confirmación en un modal', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  getStaffBookings.mockResolvedValueOnce([cash, transfer]).mockResolvedValueOnce([transfer]);
  approveCashBooking.mockResolvedValue();
  const refreshPending = renderInPanel(<AdminPendingPage />);
  const cards = await screen.findAllByRole('article');
  expect(cards[0]).toHaveAccessibleName('Turno de Bea Gómez');
  fireEvent.click(screen.getByRole('button', { name: 'Aprobar turno de Ana Pérez' }));
  const dialog = screen.getByRole('dialog', { name: '¿Aprobar el turno de Ana Pérez?' });
  expect(approveCashBooking).not.toHaveBeenCalled();
  fireEvent.click(within(dialog).getByRole('button', { name: 'Aprobar turno' }));
  expect(await screen.findByText('Turno de Ana Pérez aprobado y confirmado.')).toBeTruthy();
  expect(approveCashBooking).toHaveBeenCalledWith('cash-1');
  expect(refreshPending).toHaveBeenCalled();
  expect(screen.queryByRole('dialog')).toBeNull();
});

it('Pendientes muestra el seguimiento de pagos en línea a administradores', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  getStaffBookings.mockResolvedValue([]);
  getPaymentContinuations.mockResolvedValue([
    { id: 'review-1', bookingId: 'booking-1', status: 'REVIEW', amount: 100, currency: 'UYU' },
  ]);
  renderInPanel(<AdminPendingPage />);

  fireEvent.click(screen.getByRole('tab', { name: /Pagos/ }));
  const review = screen.getByRole('region', { name: 'Turnos sin confirmar con pago aprobado' });
  expect(await within(review).findByText(/Requiere coordinación/)).toBeInTheDocument();
});

it('Pendientes se recorre con las flechas y solo la pestaña elegida entra con Tab', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  getStaffBookings.mockResolvedValue([]);
  renderInPanel(<AdminPendingPage />);

  const approve = screen.getByRole('tab', { name: /Aprobar/ });
  const payments = screen.getByRole('tab', { name: /Pagos/ });
  const refunds = screen.getByRole('tab', { name: /Devoluciones/ });
  expect([approve, payments, refunds].map((tab) => tab.tabIndex)).toEqual([0, -1, -1]);
  approve.focus();
  fireEvent.keyDown(approve, { key: 'ArrowRight' });
  expect(document.activeElement).toBe(payments);
  fireEvent.keyDown(payments, { key: 'End' });
  expect(document.activeElement).toBe(refunds);
  fireEvent.keyDown(refunds, { key: 'ArrowRight' });
  expect(document.activeElement).toBe(approve);
  // Moverse no cambia la pestaña: se elige con Enter o un clic.
  expect(approve.getAttribute('aria-selected')).toBe('true');
  await waitFor(() => expect(getStaffBookings).toHaveBeenCalled());
});

it('Pendientes registra devoluciones en una tarjeta separada de las confirmaciones', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  getStaffBookings.mockResolvedValue([]);
  getBookingRefunds.mockResolvedValueOnce([{
    bookingId: 'booking-1', paymentId: 'payment-1', clientName: 'Ana Pérez',
    serviceName: 'Facial', method: 'BANK_TRANSFER', amount: 200,
    professionalName: 'Leniza', startsAt: '2035-06-08T10:00:00', endsAt: '2035-06-08T11:00:00',
    cancelledAt: '2035-06-07T09:00:00', cancelledBy: 'Administradora', cancellationReason: 'Cambio de agenda',
  }]).mockResolvedValueOnce([]);
  recordBookingRefund.mockResolvedValue();
  renderInPanel(<AdminPendingPage />);

  // Las devoluciones tienen su pestaña, con el contador visible aunque no esté abierta.
  expect(await screen.findByRole('tab', { name: 'Devoluciones 1' })).toBeTruthy();
  fireEvent.click(screen.getByRole('tab', { name: /Devoluciones/ }));
  const refunds = screen.getByRole('region', { name: 'Devoluciones pendientes' });
  expect(screen.queryByRole('region', { name: 'Turnos sin confirmar con pago aprobado' })).toBeNull();
  expect(await within(refunds).findByRole('heading', { name: 'Ana Pérez' })).toBeInTheDocument();
  expect(within(refunds).getByText(/Facial.*Transferencia/)).toBeInTheDocument();
  fireEvent.click(within(refunds).getByRole('button', { name: 'Ver cancelación' }));
  const details = screen.getByRole('dialog', { name: 'Detalle de la cancelación' });
  expect(within(details).getByText('Cambio de agenda')).toBeInTheDocument();
  expect(within(details).getByText('Administradora')).toBeInTheDocument();
  expect(within(details).getByText('Leniza')).toBeInTheDocument();
  expect(within(details).getByText('Importe acreditado')).toBeInTheDocument();
  expect(recordBookingRefund).not.toHaveBeenCalled();
  fireEvent.click(within(details).getByRole('button', { name: 'Cerrar detalle' }));
  fireEvent.click(within(refunds).getByRole('button', { name: 'Registrar devolución' }));
  const dialog = screen.getByRole('dialog', { name: 'Registrar devolución realizada' });
  fireEvent.change(within(dialog).getByLabelText('Referencia de la devolución'), { target: { value: 'REF-1' } });
  fireEvent.click(within(dialog).getByRole('button', { name: 'Confirmar devolución realizada' }));
  expect(await within(refunds).findByText('No hay devoluciones pendientes.')).toBeInTheDocument();
  expect(recordBookingRefund).toHaveBeenCalledWith('booking-1', 'payment-1', 'REF-1');
});

it('rechaza efectivo al asistir con motivo opcional y actualiza la bandeja', async () => {
  useAuth.mockReturnValue({ role: 'COLLABORATOR' });
  getStaffBookings.mockResolvedValueOnce([{ ...cash, cashHistory: { previousBookings: 3, noShows: 1 } }])
    .mockResolvedValueOnce([]);
  rejectCashBooking.mockResolvedValue();
  const refreshPending = renderInPanel(<AdminPendingPage />);

  expect(await screen.findByText(/Reservas anteriores: 3/)).toHaveTextContent('Inasistencias: 1');
  expect(screen.queryByRole('region', { name: 'Turnos sin confirmar con pago aprobado' })).not.toBeInTheDocument();
  expect(getPaymentContinuations).not.toHaveBeenCalled();
  expect(screen.queryByRole('region', { name: 'Devoluciones pendientes' })).not.toBeInTheDocument();
  expect(getBookingRefunds).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Rechazar turno de Ana Pérez' }));
  expect(rejectCashBooking).not.toHaveBeenCalled();
  fireEvent.submit(screen.getByRole('form', { name: 'Rechazar solicitud en efectivo' }));

  expect(await screen.findByText('Solicitud rechazada. El horario quedó libre.')).toBeTruthy();
  expect(rejectCashBooking).toHaveBeenCalledWith('cash-1', '');
  expect(rejectTransfer).not.toHaveBeenCalled();
  expect(refreshPending).toHaveBeenCalled();
});

it('Pendientes muestra la misma referencia corta que ve la clienta', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  getStaffBookings.mockResolvedValueOnce([{ ...cash, bookingId: '0190ccb4-7a2e-4f00-8000-000000000001' }]);
  renderInPanel(<AdminPendingPage />);
  const card = await screen.findByRole('article', { name: 'Turno de Ana Pérez' });
  expect(card).toHaveTextContent('Reserva 0190CCB4');
});

it('Pendientes distingue y aprueba reservas sin anticipo', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  const item = { ...cash, bookingId: 'free-1', paymentMethod: 'NO_UPFRONT', status: 'PENDING_ADMIN_APPROVAL' };
  getStaffBookings.mockResolvedValueOnce([item]).mockResolvedValueOnce([]);
  approveWithoutUpfrontBooking.mockResolvedValue();
  renderInPanel(<AdminPendingPage />);
  fireEvent.click(await screen.findByRole('button', { name: 'Aprobar turno de Ana Pérez' }));
  const dialog = screen.getByRole('dialog');
  expect(dialog).toHaveTextContent('Sin anticipo');
  fireEvent.click(within(dialog).getByRole('button', { name: 'Aprobar turno' }));
  expect(await screen.findByText('Turno de Ana Pérez aprobado y confirmado.')).toBeTruthy();
  expect(approveWithoutUpfrontBooking).toHaveBeenCalledWith('free-1');
  expect(approveCashBooking).not.toHaveBeenCalled();
});

it('Pendientes exige un motivo propio al rechazar con "Otro motivo"', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  getStaffBookings.mockResolvedValue([transfer]);
  rejectTransfer.mockResolvedValue();
  renderInPanel(<AdminPendingPage />);
  fireEvent.click(await screen.findByRole('button', { name: 'Rechazar turno de Bea Gómez' }));
  const form = screen.getByRole('form', { name: 'Rechazar comprobante' });
  expect(document.activeElement).toHaveTextContent('Volver');
  fireEvent.click(within(form).getByLabelText('Otro'));
  fireEvent.submit(form);
  expect(await within(form).findByText('Escribí el motivo del rechazo.')).toBeTruthy();
  expect(rejectTransfer).not.toHaveBeenCalled();
  fireEvent.change(within(form).getByLabelText('Motivo del rechazo'), { target: { value: 'Pago duplicado' } });
  fireEvent.submit(form);
  await waitFor(() => expect(rejectTransfer).toHaveBeenCalledWith('proof-1', 'Pago duplicado'));
  expect(approveTransfer).not.toHaveBeenCalled();
});

it('si otra persona ya resolvió la transferencia, lo explica y actualiza la bandeja', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  getStaffBookings.mockResolvedValueOnce([transfer]).mockResolvedValueOnce([]);
  rejectTransfer.mockRejectedValue(Object.assign(new Error('La transferencia ya no está pendiente'),
    { status: 422, code: 'TRANSFER_NOT_PENDING' }));
  const refreshPending = renderInPanel(<AdminPendingPage />);
  fireEvent.click(await screen.findByRole('button', { name: 'Rechazar turno de Bea Gómez' }));
  fireEvent.submit(screen.getByRole('form', { name: 'Rechazar comprobante' }));
  expect(await screen.findByText('La transferencia ya no está pendiente')).toBeTruthy();
  await waitFor(() => expect(getStaffBookings).toHaveBeenCalledTimes(2));
  expect(refreshPending).toHaveBeenCalled();
  expect(screen.queryByRole('article', { name: 'Turno de Bea Gómez' })).toBeNull();
});

it('Pendientes filtra por tipo y el colaborador no ve transferencias', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  // El filtro por medio de pago aparece recién con más de cinco pendientes.
  const many = [cash, transfer, ...[2, 3, 4, 5].map((n) => ({ ...transfer, bookingId: 'transfer-' + n,
    proofId: 'proof-' + n, clientName: 'Clienta ' + n }))];
  getStaffBookings.mockResolvedValue(many);
  const view = render(<MemoryRouter><AdminPendingPage /></MemoryRouter>);
  fireEvent.click(await screen.findByRole('button', { name: /Efectivo/ }));
  expect(screen.getAllByRole('article')).toHaveLength(1);
  expect(screen.getByRole('article')).toHaveAccessibleName('Turno de Ana Pérez');
  view.unmount();
  getStaffBookings.mockResolvedValue([cash, transfer]);
  const short = render(<MemoryRouter><AdminPendingPage /></MemoryRouter>);
  expect(await screen.findAllByRole('article')).toHaveLength(2);
  expect(screen.queryByRole('group', { name: 'Filtrar pendientes' })).toBeNull();
  short.unmount();
  getStaffBookings.mockResolvedValue([cash, transfer]);
  useAuth.mockReturnValue({ role: 'COLLABORATOR' });
  render(<MemoryRouter><AdminPendingPage /></MemoryRouter>);
  expect(await screen.findByRole('article')).toHaveAccessibleName('Turno de Ana Pérez');
  expect(screen.queryByRole('button', { name: /Transferencias/ })).toBeNull();
});

it('Hoy muestra el próximo turno, los pendientes y un estado vacío', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN', profile: { firstName: 'Leniza' } });
  // Turno en curso: empezó hace un instante y termina en un minuto.
  const today = new Date(Date.now() - 1000);
  const later = new Date(Date.now() + 60000);
  getStaffBookings.mockResolvedValue([
    { ...cash, bookingId: 'next', clientName: 'Clara Ruiz', status: 'CONFIRMED',
      startsAt: today.toISOString(), endsAt: later.toISOString() },
    cash,
  ]);
  render(<MemoryRouter><AdminHomePage /></MemoryRouter>);
  expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Hola, Leniza');
  const pending = await screen.findByRole('link', { name: /Turno por aprobar/ });
  expect(pending.getAttribute('href')).toBe('/admin/pendientes');
  expect(screen.getByRole('region', { name: /Próximo turno|Ahora/ })).toHaveTextContent('Clara Ruiz');
  expect(screen.getByText('No hay más turnos hoy.')).toBeTruthy();
});

it('Hoy permite reintentar cuando falla la carga', async () => {
  useAuth.mockReturnValue({ role: 'COLLABORATOR' });
  getStaffBookings.mockRejectedValueOnce(new Error('Sin conexión')).mockResolvedValueOnce([]);
  render(<MemoryRouter><AdminHomePage /></MemoryRouter>);
  expect(await screen.findByText('Sin conexión')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }));
  expect(await screen.findByText('No hay turnos para hoy.')).toBeTruthy();
  expect(screen.getByText('No hay turnos esperando tu aprobación.')).toBeTruthy();
});

it('Pagos guarda los datos bancarios y queda restringido para colaboradores', async () => {
  useAuth.mockReturnValue({ isAuthenticated: true, role: 'ADMIN' });
  const settings = { bankName: 'BROU', accountHolder: 'Leniza', accountType: 'CA', accountNumber: '123',
    currency: 'UYU', instructions: '' };
  getPaymentSettings.mockResolvedValue({ transferEnabled: true, cashEnabled: true, mercadoPagoEnabled: false, mercadoPagoAvailable: false, paymentHoldHours: 12, approvalHoldHours: 24, version: 0, accounts: [settings] });
  savePaymentSettings.mockImplementation(async (value) => value);
  const view = render(<MemoryRouter><AdminPaymentsPage /></MemoryRouter>);
  fireEvent.change(await screen.findByLabelText('Banco'), { target: { value: 'Itaú' } });
  expect(screen.queryByRole('region', { name: 'Turnos sin confirmar con pago aprobado' })).not.toBeInTheDocument();
  expect(getPaymentContinuations).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Guardar configuración' }));
  expect(await screen.findByText('Configuración de pagos guardada.')).toBeTruthy();
  expect(savePaymentSettings).toHaveBeenCalledWith(expect.objectContaining({ accounts: [expect.objectContaining({ bankName: 'Itaú' })] }));
  view.unmount();
  useAuth.mockReturnValue({ isAuthenticated: true, role: 'COLLABORATOR' });
  render(<MemoryRouter><AdminPaymentsPage /></MemoryRouter>);
  expect(screen.getByRole('heading', { name: 'Acceso restringido' })).toBeTruthy();
});

it('el menú del panel depende del rol y de los permisos', () => {
  const labels = (nav) => [...nav.daily, ...nav.settings].map((item) => item.label);
  expect(labels(adminNavigation('ADMIN'))).toEqual(['Hoy', 'Agenda', 'Pendientes', 'Servicios',
    'Profesionales', 'Horarios', 'Pagos', 'Usuarios y roles', 'Historial de comprobantes']);
  expect(labels(adminNavigation('COLLABORATOR', []))).toEqual(['Hoy', 'Mis turnos', 'Pendientes', 'Mis horarios']);
  expect(labels(adminNavigation('COLLABORATOR', ['MANAGE_SERVICES', 'MANAGE_AGENDA'])))
    .toEqual(['Hoy', 'Mis turnos', 'Pendientes', 'Mis horarios', 'Servicios', 'Horarios del centro']);
});

it('permite agregar cuentas y cambiar los dos plazos globales', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  getPaymentSettings.mockResolvedValue({ transferEnabled: false, cashEnabled: true,
    mercadoPagoEnabled: false, mercadoPagoAvailable: false, paymentHoldHours: 12,
    approvalHoldHours: 24, version: 4, accounts: [] });
  savePaymentSettings.mockImplementation(async (value) => value);
  render(<MemoryRouter><AdminPaymentsPage /></MemoryRouter>);
  const paymentHours = await screen.findByLabelText(/Para pagar o subir el comprobante/);
  fireEvent.change(paymentHours, { target: { value: '6' } });
  fireEvent.change(screen.getByLabelText(/Para aprobar solicitudes sin anticipo/), { target: { value: '30' } });
  fireEvent.click(screen.getByRole('button', { name: 'Agregar cuenta' }));
  for (const [label, value] of [['Banco', 'Banco nuevo'], ['Titular', 'Leniza'],
    ['Tipo de cuenta', 'CA'], ['Número de cuenta', '222']]) {
    fireEvent.change(screen.getByLabelText(label), { target: { value } });
  }
  fireEvent.click(screen.getByRole('switch', { name: 'Transferencia bancaria' }));
  fireEvent.click(screen.getByRole('button', { name: 'Guardar configuración' }));
  await waitFor(() => expect(savePaymentSettings).toHaveBeenCalledWith(expect.objectContaining({
    paymentHoldHours: 6, approvalHoldHours: 30, version: 4, transferEnabled: true,
    accounts: [expect.objectContaining({ accountNumber: '222', currency: 'UYU' })],
  })));
});

it('si otra persona cambió la configuración, pide recargar en vez de pisarla', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  const settings = { transferEnabled: false, cashEnabled: false, mercadoPagoEnabled: false,
    mercadoPagoAvailable: false, paymentHoldHours: 12, approvalHoldHours: 24, version: 1, accounts: [] };
  getPaymentSettings.mockResolvedValueOnce(settings).mockResolvedValueOnce({ ...settings, version: 2 });
  savePaymentSettings.mockRejectedValue(Object.assign(new Error('La configuración cambió'), { status: 409 }));
  render(<MemoryRouter><AdminPaymentsPage /></MemoryRouter>);
  expect(await screen.findByRole('button', { name: 'Guardar configuración' })).toBeDisabled();
  expect(screen.getByText('Todo guardado')).toBeTruthy();
  fireEvent.click(screen.getByRole('switch', { name: 'Pago al asistir' }));
  expect(screen.getByText('Tenés cambios sin guardar')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Guardar configuración' }));
  expect(await screen.findByText(/cambió mientras la editabas/)).toBeTruthy();
  expect(screen.queryByRole('form', { name: 'Configuración de pagos' })).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Recargar' }));
  expect(await screen.findByRole('button', { name: 'Guardar configuración' })).toBeTruthy();
  expect(getPaymentSettings).toHaveBeenCalledTimes(2);
});

it('Hoy suma los pagos por revisar y las devoluciones, con acceso a cada pestaña', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN', profile: { firstName: 'Leniza' } });
  getStaffBookings.mockResolvedValue([]);
  getPaymentContinuations.mockResolvedValue([{ id: 'c-1', bookingId: 'b-1', status: 'PENDING', amount: 100 }]);
  getLatePaymentIncidents.mockResolvedValue([{ id: 'i-1', bookingId: 'b-2', clientName: 'Ana', amount: 50 }]);
  getBookingRefunds.mockResolvedValue([{ bookingId: 'b-3', paymentId: 'p-1', amount: 200 }]);
  renderInPanel(<AdminHomePage />);

  const other = await screen.findByRole('list', { name: 'Otros pendientes' });
  await waitFor(() => expect(within(other).getByRole('link', { name: /2 Pagos por revisar/ })
    .getAttribute('href')).toBe('/admin/pendientes?ver=PAYMENTS'));
  expect(within(other).getByRole('link', { name: /1 Devolución pendiente/ }).getAttribute('href'))
    .toBe('/admin/pendientes?ver=REFUNDS');
});
