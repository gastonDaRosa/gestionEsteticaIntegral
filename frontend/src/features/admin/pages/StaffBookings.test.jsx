import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom';
import AdminBookingsPage from './AdminBookingsPage.jsx';
import StaffPendingBookings from '../components/StaffPendingBookings.jsx';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { listProfessionals } from '../../../api/professionalsApi.js';
import { cancelStaffBooking, getCancellationPreview } from '../../../api/bookingCancellationApi.js';
import { businessDate } from '../../../utils/dates.js';
import {
  approveCashBooking, fetchTransferProof, getLatePaymentIncidents, getStaffAgenda, getStaffAgendaDetail, getStaffBookings, proofFileName,
} from '../../../api/bookingsApi.js';

vi.mock('../../../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('../../../api/professionalsApi.js', () => ({ listProfessionals: vi.fn() }));
vi.mock('../components/StaffBookingRegistrationDialog.jsx', () => ({
  default: ({ onSaved }) => <button type="button" onClick={() => onSaved({
    bookingId: 'manual', startsAt: '2035-08-08T10:00:00',
  })}>Confirmar alta manual</button>,
}));
vi.mock('../../../api/bookingCancellationApi.js', () => ({
  cancelStaffBooking: vi.fn(), getCancellationPreview: vi.fn(),
}));
vi.mock('../../../api/bookingsApi.js', () => ({
  approveCashBooking: vi.fn(), getStaffBookings: vi.fn(),
  approveTransfer: vi.fn(), fetchTransferProof: vi.fn(), proofFileName: vi.fn(),
  getLatePaymentIncidents: vi.fn(), getStaffAgenda: vi.fn(), getStaffAgendaDetail: vi.fn(),
}));

const first = {
  bookingId: '11111111-1111-4111-8111-111111111111', professionalId: 'a',
  professionalName: 'Leniza', clientName: 'Cliente Uno', serviceName: 'Depilación',
  startsAt: '2035-06-08T10:00:00', status: 'PENDING_CASH_APPROVAL',
};

afterEach(() => {
  vi.restoreAllMocks();
  vi.resetAllMocks();
});

it('al confirmar un alta desde el historial abre la semana del turno y limpia los filtros', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);
  await screen.findAllByText('Sin turnos');
  fireEvent.click(screen.getByRole('button', { name: 'Historial' }));
  await screen.findByText('No hay reservas para este período y filtros.');
  fireEvent.change(screen.getByLabelText('Estado de la reserva'), { target: { value: 'ATTENDED' } });
  fireEvent.click(screen.getByRole('button', { name: 'Registrar reserva' }));
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar alta manual' }));

  expect(screen.getByText('Reserva registrada y confirmada.')).toBeTruthy();
  expect(screen.getByLabelText('Estado de la reserva')).toHaveValue('');
  await screen.findAllByText('Sin turnos');
  expect(getStaffAgenda).toHaveBeenLastCalledWith(expect.objectContaining({
    from: '2035-08-06', through: '2035-08-12', history: false, status: '',
  }), expect.any(AbortSignal));
});
beforeEach(() => {
  vi.spyOn(Date, 'now').mockReturnValue(Date.parse(businessDate() + 'T03:00:00Z'));
  getLatePaymentIncidents.mockResolvedValue([]);
  listProfessionals.mockResolvedValue([]);
  mockAgenda();
});

it('el profesional ve y aprueba solo sus pendientes en efectivo', async () => {
  getStaffBookings.mockResolvedValueOnce([first]).mockResolvedValueOnce([]);
  approveCashBooking.mockResolvedValue();
  render(<StaffPendingBookings />);
  expect(await screen.findByText(/Cliente Uno/)).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Aprobar turno de Cliente Uno' }));
  expect(approveCashBooking).not.toHaveBeenCalled();
  const dialog = screen.getByRole('dialog', { name: '¿Aprobar el turno de Cliente Uno?' });
  fireEvent.click(within(dialog).getByRole('button', { name: 'Aprobar turno' }));
  expect(await screen.findByText('No hay turnos para este filtro.')).toBeTruthy();
  expect(approveCashBooking).toHaveBeenCalledWith(first.bookingId);
  expect(getStaffBookings).toHaveBeenCalledWith(null, expect.any(AbortSignal));
});

it('el filtro inicial muestra solo turnos que el personal puede aprobar', async () => {
  const transfer = { ...first, bookingId: '33333333-3333-4333-8333-333333333333',
    clientName: 'Cliente Transferencia', status: 'PENDING_TRANSFER_VALIDATION', proofId: 'proof-1' };
  const awaitingClient = { ...first, bookingId: '44444444-4444-4444-8444-444444444444',
    clientName: 'Cliente Sin Comprobante', status: 'PENDING_PAYMENT' };
  getStaffBookings.mockResolvedValue([first, transfer, awaitingClient]);
  render(<StaffPendingBookings canReviewTransfers />);
  expect(await screen.findByText(/Cliente Uno/)).toBeTruthy();
  expect(screen.getByText(/Cliente Transferencia/)).toBeTruthy();
  expect(screen.queryByText(/Cliente Sin Comprobante/)).toBeNull();
  expect(screen.getByRole('combobox', { name: 'Estado o período' }).value).toBe('ACTION_REQUIRED');
  fireEvent.change(screen.getByRole('combobox', { name: 'Estado o período' }), {
    target: { value: 'ALL' },
  });
  expect(screen.getByText(/Cliente Sin Comprobante/)).toBeTruthy();
});

it('el colaborador no ve transferencias entre sus pendientes de aprobación', async () => {
  getStaffBookings.mockResolvedValue([{ ...first, status: 'PENDING_TRANSFER_VALIDATION', proofId: 'proof-1' }]);
  render(<StaffPendingBookings />);
  expect(await screen.findByText('No hay turnos para este filtro.')).toBeTruthy();
});

it('Admin filtra los turnos por profesional', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  listProfessionals.mockResolvedValue([{ id: 'a', name: 'Leniza' }, { id: 'b', name: 'Otra profesional' }]);
  getLatePaymentIncidents.mockResolvedValue([]);
  mockAgenda([{ ...first, professionalId: 'b' }], { services: [{ id: 'dep', name: 'Depilación' }] });
  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);
  // Con más de una profesional, el filtro son chips.
  fireEvent.click(await screen.findByRole('button', { name: /Otra profesional/ }));
  fireEvent.click(screen.getByRole('button', { name: 'Historial' }));
  expect(await screen.findByRole('heading', { name: /Cliente Uno/ })).toBeTruthy();
  fireEvent.change(screen.getByRole('combobox', { name: 'Servicio' }), { target: { value: 'dep' } });
  fireEvent.change(screen.getByRole('combobox', { name: 'Estado de la reserva' }), { target: { value: 'CONFIRMED' } });
  await waitFor(() => expect(getStaffAgenda).toHaveBeenLastCalledWith(expect.objectContaining({
    professionalId: 'b', serviceId: 'dep', status: 'CONFIRMED', history: true,
  }), expect.any(AbortSignal)));
});

it('el historial permite ver turnos confirmados al elegir Todos', async () => {
  getStaffBookings.mockResolvedValue([{ ...first, status: 'CONFIRMED' }]);
  render(<StaffPendingBookings />);
  expect(await screen.findByText('No hay turnos para este filtro.')).toBeTruthy();
  fireEvent.change(screen.getByRole('combobox', { name: 'Estado o período' }), {
    target: { value: 'ALL' },
  });
  expect(screen.getByText(/Cliente Uno/)).toBeTruthy();
  expect(screen.getByText('Turno confirmado')).toBeTruthy();
  expect(screen.queryByRole('button', { name: /Aprobar turno/ })).toBeNull();
});

it('filtra turnos pasados usando la hora de finalización', async () => {
  const past = { ...first, bookingId: '22222222-2222-4222-8222-222222222222',
    clientName: 'Cliente Anterior', status: 'ATTENDED',
    startsAt: '2020-01-01T10:00:00', endsAt: '2020-01-01T11:00:00' };
  getStaffBookings.mockResolvedValue([first, past]);
  render(<StaffPendingBookings />);
  expect(await screen.findByText(/Cliente Uno/)).toBeTruthy();
  fireEvent.change(screen.getByRole('combobox', { name: 'Estado o período' }), {
    target: { value: 'PAST' },
  });
  expect(screen.getByText(/Cliente Anterior/)).toBeTruthy();
  expect(screen.queryByText(/Cliente Uno/)).toBeNull();
});

it('el colaborador abre sus turnos sin selector de otros profesionales', async () => {
  useAuth.mockReturnValue({ role: 'COLLABORATOR' });
  mockAgenda([first]);
  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);
  expect(await screen.findByRole('heading', { name: 'Mis turnos' })).toBeTruthy();
  expect(screen.queryByRole('group', { name: 'Profesional' })).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Historial' }));
  expect(await screen.findByRole('heading', { name: /Cliente Uno/ })).toBeTruthy();
  expect(getStaffAgenda).toHaveBeenLastCalledWith(expect.objectContaining({
    professionalId: '', history: true,
  }), expect.any(AbortSignal));
});

function thisWeek(hour) {
  return `${businessDate()}T${String(hour).padStart(2, '0')}:00:00`;
}

function mockAgenda(items = [], extra = {}) {
  const entries = items.map((booking) => ({ booking, status: booking.status, held: false }));
  getStaffAgenda.mockImplementation(async ({ from, through, history }) => ({
    from, through, specialDays: [], services: [], slots: [],
    bookings: entries.filter(({ status }) => history || !status.startsWith('CANCELLED')),
    ...extra,
  }));
  getStaffAgendaDetail.mockImplementation(async (id) => ({
    entry: entries.find(({ booking }) => booking.bookingId === id),
    paymentStatus: 'APPROVED', canCancel: true, canReschedule: true,
  }));
}

it('la vista semanal muestra los turnos de esta semana y abre su detalle', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  listProfessionals.mockResolvedValue([]);
  mockAgenda([
    { ...first, status: 'CONFIRMED', startsAt: thisWeek(10), endsAt: thisWeek(11) },
    { ...first, bookingId: 'cancelled', clientName: 'Cliente Cancelada', status: 'CANCELLED_BY_CLIENT',
      startsAt: thisWeek(12), endsAt: thisWeek(13) },
  ]);
  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);
  expect(screen.getByRole('button', { name: 'Semana' }).getAttribute('aria-pressed')).toBe('true');
  fireEvent.click(await screen.findByRole('button', { name: /Cliente Uno/ }));
  const dialog = await screen.findByRole('dialog', { name: 'Cliente Uno' });
  expect(dialog).toHaveTextContent('Depilación');
  expect(dialog).toHaveTextContent('Turno confirmado');
  expect(dialog).toHaveTextContent('Estado del pagoAprobado');
  expect(screen.queryByText(/Cliente Cancelada/)).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Cerrar' }));
  expect(screen.queryByRole('dialog')).toBeNull();
});

it('la vista semanal permite moverse entre semanas', async () => {
  useAuth.mockReturnValue({ role: 'COLLABORATOR' });
  getStaffBookings.mockResolvedValue([]);
  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);
  await screen.findAllByText('Sin turnos');
  expect(screen.queryByRole('button', { name: 'Ir a esta semana' })).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Semana siguiente' }));
  fireEvent.click(screen.getByRole('button', { name: 'Ir a esta semana' }));
  await screen.findAllByText('Sin turnos');
  expect(screen.queryByRole('button', { name: 'Ir a esta semana' })).toBeNull();
});

it('al aprobar desde Pendientes actualiza el contador del menú', async () => {
  const refreshPending = vi.fn();
  getStaffBookings.mockResolvedValueOnce([first]).mockResolvedValueOnce([]);
  approveCashBooking.mockResolvedValue();
  render(<MemoryRouter><Routes>
    <Route element={<Outlet context={{ refreshPending }} />}>
      <Route index element={<StaffPendingBookings />} />
    </Route>
  </Routes></MemoryRouter>);
  fireEvent.click(await screen.findByRole('button', { name: 'Aprobar turno de Cliente Uno' }));
  fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Aprobar turno' }));
  await waitFor(() => expect(refreshPending).toHaveBeenCalled());
});

// El backend envía en "proofs" solo los comprobantes que la sesión puede ver; "proofId" es el que espera revisión.
const acceptedProof = { proofId: 'proof-approved', reviewStatus: 'ACCEPTED', submittedAt: '2035-06-01T09:00:00' };
const rejectedProof = { proofId: 'proof-rejected', reviewStatus: 'REJECTED', submittedAt: '2035-06-01T10:00:00' };
const approvedTransfer = { ...first, bookingId: '55555555-5555-4555-8555-555555555555',
  clientName: 'Cliente Aprobada', paymentMethod: 'BANK_TRANSFER', status: 'CONFIRMED', proofId: null,
  proofs: [acceptedProof] };
const rejectedTransfer = { ...first, bookingId: '66666666-6666-4666-8666-666666666666',
  clientName: 'Cliente Rechazada', paymentMethod: 'BANK_TRANSFER', status: 'CANCELLED_BY_BUSINESS',
  proofId: null, proofs: [rejectedProof] };

function showAll() {
  fireEvent.change(screen.getByRole('combobox', { name: 'Estado o período' }), { target: { value: 'ALL' } });
}

function mockObjectUrls(url = 'blob:comprobante') {
  Object.defineProperty(URL, 'createObjectURL', { value: vi.fn(() => url), configurable: true });
  Object.defineProperty(URL, 'revokeObjectURL', { value: vi.fn(), configurable: true });
}

it('Admin consulta desde el historial el comprobante de una transferencia ya revisada', async () => {
  mockObjectUrls('blob:comprobante-aprobado');
  getStaffBookings.mockResolvedValue([approvedTransfer, rejectedTransfer]);
  fetchTransferProof.mockResolvedValue(new Blob(['png'], { type: 'image/png' }));
  proofFileName.mockReturnValue('comprobante-proof-approved.png');

  render(<StaffPendingBookings canReviewTransfers />);
  // Ya revisadas: no vuelven a la bandeja de turnos por aprobar.
  expect(await screen.findByText('No hay turnos para este filtro.')).toBeTruthy();
  showAll();
  expect(screen.getByRole('button', { name: 'Ver comprobante de Cliente Rechazada' })).toBeTruthy();
  expect(screen.queryByRole('button', { name: /Aprobar turno/ })).toBeNull();

  fireEvent.click(screen.getByRole('button', { name: 'Ver comprobante de Cliente Aprobada' }));
  const dialog = screen.getByRole('dialog', { name: 'Comprobante de Cliente Aprobada' });
  expect(dialog).toHaveTextContent('Estado: Aceptado');
  expect(await within(dialog).findByAltText('Comprobante de transferencia de Cliente Aprobada')).toBeTruthy();
  expect(fetchTransferProof).toHaveBeenCalledWith('proof-approved');
  const download = screen.getByRole('link', { name: 'Descargar comprobante' });
  expect(download.getAttribute('href')).toBe('blob:comprobante-aprobado');
  expect(download.getAttribute('download')).toBe('comprobante-proof-approved.png');
});

it('sin comprobantes no hay acción para ver el comprobante', async () => {
  const withoutProof = { ...approvedTransfer, clientName: 'Cliente Sin Comprobante', proofs: [] };
  getStaffBookings.mockResolvedValue([withoutProof]);
  render(<StaffPendingBookings canReviewTransfers />);
  await screen.findByText('No hay turnos para este filtro.');
  showAll();
  expect(screen.getByText(/Cliente Sin Comprobante/)).toBeTruthy();
  expect(screen.queryByRole('button', { name: /Ver comprobante/ })).toBeNull();
  expect(fetchTransferProof).not.toHaveBeenCalled();
});

it('el colaborador ve los comprobantes de sus turnos, pero no puede aprobarlos', async () => {
  mockObjectUrls();
  const awaitingReview = { ...approvedTransfer, status: 'PENDING_TRANSFER_VALIDATION', proofId: 'proof-pending',
    proofs: [{ proofId: 'proof-pending', reviewStatus: 'PENDING', submittedAt: '2035-06-01T09:00:00' }] };
  getStaffBookings.mockResolvedValue([awaitingReview]);
  fetchTransferProof.mockResolvedValue(new Blob(['%PDF'], { type: 'application/pdf' }));
  render(<StaffPendingBookings />);
  await screen.findByText('No hay turnos para este filtro.');
  showAll();
  expect(screen.queryByRole('button', { name: /Aprobar turno/ })).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Ver comprobante de Cliente Aprobada' }));
  const dialog = screen.getByRole('dialog', { name: 'Comprobante de Cliente Aprobada' });
  expect(dialog).toHaveTextContent('Estado: En revisión');
  expect(await within(dialog).findByTitle('Comprobante de transferencia de Cliente Aprobada en PDF')).toBeTruthy();
  expect(fetchTransferProof).toHaveBeenCalledWith('proof-pending');
});

it('si un turno tiene varios comprobantes los distingue por número y estado', async () => {
  mockObjectUrls();
  const several = { ...rejectedTransfer, status: 'PENDING_TRANSFER_VALIDATION', proofId: 'proof-new',
    proofs: [rejectedProof, { proofId: 'proof-new', reviewStatus: 'PENDING', submittedAt: '2035-06-02T09:00:00' }] };
  getStaffBookings.mockResolvedValue([several]);
  fetchTransferProof.mockResolvedValue(new Blob(['png'], { type: 'image/png' }));
  render(<StaffPendingBookings canReviewTransfers />);
  expect(await screen.findByText(/Cliente Rechazada/)).toBeTruthy();
  expect(screen.getByRole('button', { name: 'Ver comprobante 1 de 2 de Cliente Rechazada, rechazado' }))
    .toHaveTextContent('Comprobante 1 de 2 · Rechazado');
  fireEvent.click(screen.getByRole('button', { name: 'Ver comprobante 2 de 2 de Cliente Rechazada, en revisión' }));
  const dialog = screen.getByRole('dialog', { name: 'Comprobante 2 de 2 de Cliente Rechazada' });
  expect(await within(dialog).findByAltText('Comprobante de transferencia de Cliente Rechazada')).toBeTruthy();
  expect(fetchTransferProof).toHaveBeenCalledWith('proof-new');
  // No hay acciones para cargar o reemplazar comprobantes.
  expect(screen.queryByRole('button', { name: /Subir|Reemplazar|Eliminar/ })).toBeNull();
});

it('informa si falta el archivo del comprobante', async () => {
  getStaffBookings.mockResolvedValue([approvedTransfer]);
  fetchTransferProof.mockRejectedValue(Object.assign(
    new Error('El archivo del comprobante no está disponible'), { status: 404, code: 'PROOF_FILE_MISSING' }));
  render(<StaffPendingBookings canReviewTransfers />);
  await screen.findByText('No hay turnos para este filtro.');
  showAll();
  fireEvent.click(screen.getByRole('button', { name: 'Ver comprobante de Cliente Aprobada' }));
  expect(await within(screen.getByRole('dialog')).findByRole('alert'))
    .toHaveTextContent('El archivo del comprobante no está disponible');
  expect(screen.queryByRole('link', { name: 'Descargar comprobante' })).toBeNull();
});

it('desde el detalle de la agenda semanal se ve el comprobante y se vuelve al turno', async () => {
  mockObjectUrls();
  useAuth.mockReturnValue({ role: 'COLLABORATOR' });
  mockAgenda([
    { ...approvedTransfer, startsAt: thisWeek(10), endsAt: thisWeek(11) },
    { ...first, bookingId: 'sin-comprobante', clientName: 'Cliente Efectivo', status: 'CONFIRMED',
      startsAt: thisWeek(12), endsAt: thisWeek(13), proofs: [] },
  ]);
  fetchTransferProof.mockResolvedValue(new Blob(['png'], { type: 'image/png' }));
  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);

  fireEvent.click(await screen.findByRole('button', { name: /Cliente Efectivo/ }));
  expect(within(await screen.findByRole('dialog', { name: 'Cliente Efectivo' }))
    .queryByRole('button', { name: /Ver comprobante/ })).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Cerrar' }));

  fireEvent.click(screen.getByRole('button', { name: /Cliente Aprobada/ }));
  fireEvent.click(within(await screen.findByRole('dialog', { name: 'Cliente Aprobada' }))
    .getByRole('button', { name: 'Ver comprobante de Cliente Aprobada' }));
  const proofDialog = screen.getByRole('dialog', { name: 'Comprobante de Cliente Aprobada' });
  expect(await within(proofDialog).findByAltText('Comprobante de transferencia de Cliente Aprobada')).toBeTruthy();
  expect(fetchTransferProof).toHaveBeenCalledWith('proof-approved');
  fireEvent.click(within(proofDialog).getByRole('button', { name: 'Cerrar' }));
  expect(screen.getByRole('dialog', { name: 'Cliente Aprobada' })).toBeTruthy();
});

it('marca en la semana los días de Jornada Especial con el tag JE', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  listProfessionals.mockResolvedValue([]);
  mockAgenda([], { specialDays: [businessDate()] });
  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);
  const tag = await screen.findByText('Jornada Especial', { selector: '.sr-only' });
  const day = tag.closest('li');
  expect(day.className).toContain('week-day--special');
  expect(day.className).toContain('week-day--today');
  expect(within(day).getByText('Hoy')).toBeTruthy();
  expect(document.querySelectorAll('.week-day--special')).toHaveLength(1);
});

it('en la tira del celular marca la Jornada Especial con JE y lo anuncia', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  listProfessionals.mockResolvedValue([]);
  mockAgenda([], { specialDays: [businessDate()] });
  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);
  const strip = await screen.findByRole('group', { name: 'Elegir día' });
  const special = within(strip).getByRole('button', { name: /, Jornada especial, sin turnos$/ });
  expect(special.className).toContain('is-special');
  expect(special.className).toContain('is-today');
  expect(special).toHaveTextContent('JE');
  expect(within(strip).getAllByRole('button').filter((day) => day.className.includes('is-special'))).toHaveLength(1);
  expect(within(strip).getAllByRole('button').filter((day) => /Jornada especial/.test(day.getAttribute('aria-label'))))
    .toHaveLength(1);
});

it('si falla la agenda, informa el error y permite reintentar', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  listProfessionals.mockResolvedValue([]);
  getStaffBookings.mockResolvedValue([]);
  getStaffAgenda.mockRejectedValueOnce(new Error('Falla técnica'));
  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);
  expect(await screen.findByRole('alert')).toHaveTextContent('No pudimos cargar la agenda');
  expect(screen.queryByText('Sin turnos')).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }));
  expect(await screen.findAllByText('Sin turnos')).toHaveLength(7);
});

it('revisa el nuevo pago antes de confirmar la cancelación administrativa', async () => {
  useAuth.mockReturnValue({ role: 'COLLABORATOR' });
  const item = { ...first, startsAt: thisWeek(22), endsAt: thisWeek(23), status: 'CONFIRMED' };
  const initial = { booking: item, reviewToken: 'initial', cancellable: true, payments: [],
    refundAmount: 0, reservedSessions: 0 };
  const changed = { ...initial, reviewToken: 'changed', refundAmount: 200,
    payments: [{ id: 'payment', status: 'APPROVED', method: 'BANK_TRANSFER', amount: 200 }] };
  const cancelled = { ...changed, booking: { ...item, status: 'CANCELLED_BY_BUSINESS' }, cancellable: false };
  mockAgenda([item]);
  getCancellationPreview.mockResolvedValue(initial);
  cancelStaffBooking.mockResolvedValueOnce({ current: changed, cancelled: false })
    .mockResolvedValueOnce({ current: cancelled, cancelled: true, noticeQueued: true });

  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);
  fireEvent.click(await screen.findByRole('button', { name: /Cliente Uno/ }));
  fireEvent.click(await screen.findByRole('button', { name: 'Cancelar reserva' }));
  fireEvent.change(await screen.findByLabelText('Motivo de la cancelación'), { target: { value: 'Cambio de agenda' } });
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar cancelación' }));
  expect(await screen.findByText(/La reserva cambió/)).toBeTruthy();
  expect(screen.getByText(/Quedará pendiente una devolución manual/)).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar cancelación' }));
  expect(await screen.findByText(/La reserva fue cancelada/)).toBeTruthy();
  expect(cancelStaffBooking).toHaveBeenLastCalledWith(item.bookingId, {
    reviewToken: 'changed', reason: 'Cambio de agenda', voucherEffect: null,
  });
});

it('muestra horarios y bloqueos sin reservas y permite consultar canceladas desde el historial', async () => {
  useAuth.mockReturnValue({ role: 'COLLABORATOR' });
  mockAgenda([{ ...rejectedTransfer, startsAt: thisWeek(12), endsAt: thisWeek(13) }], {
    slots: [
      { type: 'AVAILABLE', startsAt: thisWeek(9), endsAt: thisWeek(10), description: 'Depilación' },
      { type: 'BLOCKED', startsAt: thisWeek(10), endsAt: thisWeek(11), description: 'Bloqueo del centro' },
    ],
  });
  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);
  expect(await screen.findByText('Bloqueo del centro')).toBeTruthy();
  expect(screen.queryByText(/Disponible · 09:00/)).toBeNull();
  const availability = screen.getByRole('switch', { name: 'Ver horarios libres' });
  expect(availability).not.toBeChecked();
  fireEvent.click(availability);
  expect(screen.getByText('Disponible · 09:00 a 10:00')).toBeVisible();
  expect(screen.queryByText(/Cliente Rechazada/)).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Historial' }));
  expect(await screen.findByRole('heading', { name: /Cliente Rechazada/ })).toBeTruthy();
  fireEvent.change(screen.getByLabelText('Hasta'), { target: { value: '2000-01-01' } });
  expect(screen.getByRole('alert')).toHaveTextContent('Se muestra la última consulta válida');
  expect(screen.getByRole('heading', { name: /Cliente Rechazada/ })).toBeTruthy();
});

it('actualiza el detalle si cambia la reserva antes de iniciar una acción', async () => {
  useAuth.mockReturnValue({ role: 'COLLABORATOR' });
  const item = { ...first, startsAt: thisWeek(10), endsAt: thisWeek(11), status: 'CONFIRMED' };
  mockAgenda([item]);
  getStaffAgendaDetail.mockResolvedValueOnce({
    entry: { booking: item, status: 'CONFIRMED' }, canCancel: true,
  }).mockResolvedValueOnce({
    entry: { booking: { ...item, status: 'CANCELLED_BY_BUSINESS' }, status: 'CANCELLED_BY_BUSINESS' },
    canCancel: false,
  });
  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);
  fireEvent.click(await screen.findByRole('button', { name: /Cliente Uno/ }));
  fireEvent.click(await screen.findByRole('button', { name: 'Cancelar reserva' }));
  expect(await screen.findByText('La reserva cambió. Revisá el detalle actualizado.')).toBeTruthy();
  await screen.findByRole('list', { name: 'Semana' });
  expect(screen.queryByRole('button', { name: 'Cancelar reserva' })).toBeNull();
  expect(getCancellationPreview).not.toHaveBeenCalled();
});

it('distingue el turno pasado y conserva el detalle sin acciones de cambio', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  vi.mocked(Date.now).mockReturnValue(Date.parse(thisWeek(12) + '-03:00'));
  mockAgenda([{ ...first, startsAt: thisWeek(10), endsAt: thisWeek(11), status: 'CONFIRMED' }]);
  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);

  const booking = await screen.findByRole('button', { name: /Cliente Uno.*Turno pasado/ });
  expect(booking).toHaveClass('agenda-slot--past');
  fireEvent.click(booking);
  const detail = await screen.findByRole('dialog', { name: 'Cliente Uno' });
  expect(detail).toHaveTextContent('Turno confirmado');
  expect(detail).toHaveTextContent('Turno pasado · atención por registrar');
  expect(within(detail).queryByRole('button', { name: /Cancelar reserva|Reprogramar/ })).toBeNull();
});

it('lleva la semana seleccionada y el estado compatible al historial', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);
  await screen.findAllByText('Sin turnos');
  fireEvent.click(screen.getByRole('button', { name: 'Semana anterior' }));
  await screen.findAllByText('Sin turnos');
  const from = screen.getByLabelText('Ir a una fecha').value;
  fireEvent.change(screen.getByLabelText('Estado de la reserva'), { target: { value: 'CONFIRMED' } });
  fireEvent.click(screen.getByRole('button', { name: 'Historial' }));
  expect(screen.getByLabelText('Desde')).toHaveValue(from);
  expect(screen.getByLabelText('Estado de la reserva')).toHaveValue('CONFIRMED');
  await screen.findByText('No hay reservas para este período y filtros.');
});
