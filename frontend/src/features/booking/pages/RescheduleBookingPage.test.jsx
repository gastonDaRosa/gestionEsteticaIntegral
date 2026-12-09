import { afterEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import RescheduleBookingPage from './RescheduleBookingPage.jsx';
import { getMyBooking, getMyRescheduleOptions, rescheduleMyBooking } from '../../../api/bookingsApi.js';
import { addDays, businessDate } from '../../../utils/dates.js';

vi.mock('../../../api/bookingsApi.js', () => ({
  getMyBooking: vi.fn(), getMyRescheduleOptions: vi.fn(), rescheduleMyBooking: vi.fn(),
}));

const bookingId = '223e4567-e89b-42d3-a456-426614174000';
const current = addDays(businessDate(), 10);
const day = addDays(businessDate(), 2);
const booking = {
  bookingId, serviceId: 'service-1', serviceName: 'Depilación', professionalName: 'Leniza',
  startsAt: `${current}T10:00:00`, endsAt: `${current}T11:00:00`, status: 'CONFIRMED', heldUntil: null,
  agreedPrice: 1000, agreedDeposit: 200, paymentMethod: 'BANK_TRANSFER', paymentStatus: 'APPROVED',
  transferDetails: null, requestedPaymentAmount: 200, clientRescheduleCount: 0,
};

function DetailProbe() {
  const { state } = useLocation();
  return <p>Detalle: {JSON.stringify(state)}</p>;
}

function open() {
  return render(<MemoryRouter initialEntries={[`/mis-turnos/${bookingId}/reprogramar`]}><Routes>
    <Route path="/mis-turnos/:bookingId/reprogramar" element={<RescheduleBookingPage />} />
    <Route path="/mis-turnos/:bookingId" element={<DetailProbe />} />
  </Routes></MemoryRouter>);
}

function withOptions(starts = [`${day}T09:00:00`, `${day}T14:00:00`]) {
  getMyRescheduleOptions.mockImplementation((id, date) => Promise.resolve(date === day ? starts : []));
}

async function chooseFourteen() {
  fireEvent.click(await screen.findByRole('button', { name: '14:00' }));
  fireEvent.click(screen.getByRole('button', { name: 'Continuar' }));
  return screen.getByRole('dialog', { name: '¿Cambiar tu turno?' });
}

afterEach(() => vi.resetAllMocks());

describe('reprogramar un turno propio (CU15)', () => {
  it('muestra el turno actual y los horarios libres desde mañana, del mismo tratamiento', async () => {
    getMyBooking.mockResolvedValue(booking);
    withOptions();
    open();

    expect(await screen.findByRole('heading', { name: 'Reprogramar turno' })).toBeTruthy();
    expect(screen.getByText('Turno actual')).toBeTruthy();
    expect(screen.getByText(/con Leniza · 60 minutos/)).toBeTruthy();
    expect(await screen.findByRole('button', { name: '09:00' })).toBeTruthy();
    const requested = getMyRescheduleOptions.mock.calls.map(([, date]) => date);
    expect(requested).toHaveLength(7);
    expect(requested).not.toContain(businessDate());
    expect(requested[0]).toBe(addDays(businessDate(), 1));
  });

  it('pide confirmación con el antes, el después y el aviso de única vez, y volver no cambia nada', async () => {
    getMyBooking.mockResolvedValue(booking);
    withOptions();
    open();

    const dialog = await chooseFourteen();
    expect(within(dialog).getByText('Antes')).toBeTruthy();
    expect(within(dialog).getByText(/· 14:00$/)).toBeTruthy();
    expect(within(dialog).getByText(/única reprogramación/)).toBeTruthy();
    expect(within(dialog).getByText(/sigue asociado/)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Volver' }));

    expect(screen.queryByRole('dialog')).toBeNull();
    expect(rescheduleMyBooking).not.toHaveBeenCalled();
  });

  it('al confirmar envía el horario que tenía a la vista y vuelve al detalle con el resultado', async () => {
    getMyBooking.mockResolvedValue(booking);
    withOptions();
    rescheduleMyBooking.mockResolvedValue({ booking: { ...booking, startsAt: `${day}T14:00:00` }, noticeQueued: true });
    open();

    fireEvent.click(within(await chooseFourteen()).getByRole('button', { name: 'Sí, cambiar turno' }));

    expect(await screen.findByText(/"rescheduled":\{"noticeQueued":true\}/)).toBeTruthy();
    expect(rescheduleMyBooking).toHaveBeenCalledWith(bookingId, booking.startsAt, `${day}T14:00:00`);
  });

  it('si el horario se ocupó mientras confirmaba, lo avisa y actualiza el día (E4)', async () => {
    getMyBooking.mockResolvedValue(booking);
    getMyRescheduleOptions.mockImplementation((id, date) => Promise.resolve(date === day
      ? (getMyRescheduleOptions.mock.calls.length > 7 ? [`${day}T09:00:00`] : [`${day}T09:00:00`, `${day}T14:00:00`])
      : []));
    rescheduleMyBooking.mockRejectedValue(Object.assign(new Error('El horario seleccionado ya está ocupado'),
      { status: 409, code: 'SLOT_UNAVAILABLE' }));
    open();

    fireEvent.click(within(await chooseFourteen()).getByRole('button', { name: 'Sí, cambiar turno' }));

    expect(await screen.findByText('Ese horario se acaba de ocupar. Elegí otro.')).toBeTruthy();
    expect(screen.queryByRole('dialog')).toBeNull();
    await waitFor(() => expect(screen.queryByRole('button', { name: '14:00' })).toBeNull());
    expect(screen.getByRole('button', { name: '09:00' })).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Continuar' })).toBeDisabled();
  });

  it('si el servidor ya no lo permite, vuelve al detalle con su mensaje', async () => {
    getMyBooking.mockResolvedValue(booking);
    withOptions();
    rescheduleMyBooking.mockRejectedValue(Object.assign(new Error('Faltan menos de 24 horas para tu turno.'),
      { status: 422, code: 'RESCHEDULE_TOO_LATE' }));
    open();

    fireEvent.click(within(await chooseFourteen()).getByRole('button', { name: 'Sí, cambiar turno' }));

    expect(await screen.findByText(/"rescheduleError":"Faltan menos de 24 horas para tu turno."/)).toBeTruthy();
  });

  it('un error de conexión se muestra dentro de la confirmación para reintentar', async () => {
    getMyBooking.mockResolvedValue(booking);
    withOptions();
    rescheduleMyBooking.mockRejectedValue(Object.assign(new Error('Sin conexión.'), { status: 0 }));
    open();

    const dialog = await chooseFourteen();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Sí, cambiar turno' }));

    expect(await within(dialog).findByRole('alert')).toHaveTextContent('Sin conexión.');
    expect(within(dialog).getByRole('button', { name: 'Sí, cambiar turno' })).toBeEnabled();
  });

  it('si ya se reprogramó una vez no muestra horarios y explica qué hacer (E2)', async () => {
    getMyBooking.mockResolvedValue({ ...booking, clientRescheduleCount: 1 });
    open();

    expect(await screen.findByRole('alert')).toHaveTextContent('Este turno ya fue reprogramado una vez');
    expect(screen.getByRole('link', { name: 'Volver a tu turno' })).toBeTruthy();
    expect(getMyRescheduleOptions).not.toHaveBeenCalled();
  });

  it('si el servidor rechaza la consulta de horarios, muestra su mensaje en lugar de la tira', async () => {
    getMyBooking.mockResolvedValue(booking);
    getMyRescheduleOptions.mockRejectedValue(Object.assign(new Error('Esta reserva ya no se puede reprogramar.'),
      { status: 409, code: 'BOOKING_NOT_RESCHEDULABLE' }));
    open();

    expect(await screen.findByText('Esta reserva ya no se puede reprogramar.')).toBeTruthy();
    expect(screen.queryByRole('group', { name: 'Días' })).toBeNull();
  });
});
