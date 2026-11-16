import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Outlet, Route, Routes } from 'react-router-dom';
import AdminBookingsPage from './AdminBookingsPage.jsx';
import StaffPendingBookings from '../components/StaffPendingBookings.jsx';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { listProfessionals } from '../../../api/professionalsApi.js';
import { approveCashBooking, getLatePaymentIncidents, getStaffBookings } from '../../../api/bookingsApi.js';

vi.mock('../../../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('../../../api/professionalsApi.js', () => ({ listProfessionals: vi.fn() }));
vi.mock('../../../api/bookingsApi.js', () => ({
  approveCashBooking: vi.fn(), getStaffBookings: vi.fn(),
  approveTransfer: vi.fn(), downloadTransferProof: vi.fn(),
  getLatePaymentIncidents: vi.fn(),
}));

const first = {
  bookingId: '11111111-1111-4111-8111-111111111111', professionalId: 'a',
  professionalName: 'Leniza', clientName: 'Cliente Uno', serviceName: 'Depilación',
  startsAt: '2035-06-08T10:00:00', status: 'PENDING_CASH_APPROVAL',
};

afterEach(() => vi.resetAllMocks());
beforeEach(() => getLatePaymentIncidents.mockResolvedValue([]));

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
  getStaffBookings.mockResolvedValue([first]);
  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);
  expect(await screen.findByRole('option', { name: 'Otra profesional' })).toBeTruthy();
  fireEvent.change(screen.getByRole('combobox', { name: 'Profesional' }), { target: { value: 'b' } });
  fireEvent.click(screen.getByRole('button', { name: 'Historial' }));
  expect(await screen.findByText(/Cliente Uno/)).toBeTruthy();
  expect(screen.getByRole('combobox', { name: 'Estado o período' }).value).toBe('UPCOMING');
  expect(getStaffBookings).toHaveBeenCalledWith('b', expect.any(AbortSignal));
});

it('Admin ve los pagos tardíos por resolver en el panel de turnos', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  listProfessionals.mockResolvedValue([]);
  getStaffBookings.mockResolvedValue([]);
  getLatePaymentIncidents.mockResolvedValue([{ id: 'incident-1', bookingId: first.bookingId,
    clientName: 'Cliente Uno', clientPhone: '+59899123456', serviceName: 'Depilación',
    amount: 1000, reason: 'Horario ocupado' }]);

  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);
  expect(await screen.findByRole('heading', { name: 'Pagos tardíos por resolver' })).toBeTruthy();
  expect(screen.getByText(/Horario ocupado/)).toBeTruthy();
  expect(screen.getByText(/Contacto: \+59899123456/)).toBeTruthy();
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
  getStaffBookings.mockResolvedValue([first]);
  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);
  expect(await screen.findByRole('heading', { name: 'Mis turnos profesionales' })).toBeTruthy();
  expect(screen.queryByRole('combobox', { name: 'Profesional' })).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Historial' }));
  expect(await screen.findByText(/Cliente Uno/)).toBeTruthy();
  expect(getStaffBookings).toHaveBeenCalledWith(null, expect.any(AbortSignal));
});

function thisWeek(hour) {
  const day = new Date();
  day.setHours(hour, 0, 0, 0);
  return day.toISOString();
}

it('la vista semanal muestra los turnos de esta semana y abre su detalle', async () => {
  useAuth.mockReturnValue({ role: 'ADMIN' });
  listProfessionals.mockResolvedValue([]);
  getStaffBookings.mockResolvedValue([
    { ...first, status: 'CONFIRMED', startsAt: thisWeek(10), endsAt: thisWeek(11) },
    { ...first, bookingId: 'cancelled', clientName: 'Cliente Cancelada', status: 'CANCELLED_BY_CLIENT',
      startsAt: thisWeek(12), endsAt: thisWeek(13) },
  ]);
  render(<MemoryRouter><AdminBookingsPage /></MemoryRouter>);
  expect(screen.getByRole('button', { name: 'Semana' }).getAttribute('aria-pressed')).toBe('true');
  fireEvent.click(await screen.findByRole('button', { name: /Cliente Uno/ }));
  const dialog = screen.getByRole('dialog', { name: 'Cliente Uno' });
  expect(dialog).toHaveTextContent('Depilación');
  expect(dialog).toHaveTextContent('Turno confirmado');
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
  expect(screen.queryByRole('button', { name: 'Ir a esta semana' })).toBeNull();
});

it('al aprobar desde el historial actualiza el contador del menú', async () => {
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
