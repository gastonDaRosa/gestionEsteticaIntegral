import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { getRescheduleOptions, rescheduleStaffBooking } from '../../../api/bookingsApi.js';
import { addDays, businessDate } from '../../../utils/dates.js';
import BookingRescheduleDialog from './BookingRescheduleDialog.jsx';

vi.mock('../../../api/bookingsApi.js', () => ({
  getRescheduleOptions: vi.fn(),
  rescheduleStaffBooking: vi.fn(),
}));

it('elige día y hora en la tira, revalida el horario y confirma con el horario original', async () => {
  const day = addDays(businessDate(), 3);
  const item = { bookingId: 'turno', startsAt: `${day}T10:00:00`, professionalName: 'Leniza',
    clientName: 'Cliente de prueba', serviceName: 'Tratamiento de prueba' };
  const destination = `${day}T12:00:00`;
  const updated = { booking: { ...item, startsAt: destination }, noticeQueued: true };
  getRescheduleOptions.mockImplementation((id, date) => Promise.resolve({
    booking: item, starts: date === day ? [destination] : [],
  }));
  rescheduleStaffBooking.mockResolvedValue(updated);
  const onSaved = vi.fn();

  render(<BookingRescheduleDialog item={item} onClose={vi.fn()} onSaved={onSaved} />);
  // Abre en la semana del turno, con el día del turno elegido.
  const days = screen.getByRole('group', { name: 'Días' });
  await waitFor(() => expect(within(days).getByRole('button', { pressed: true }))
    .toHaveAccessibleName(/1 horario$/));
  fireEvent.click(await screen.findByRole('button', { name: '12:00' }));
  fireEvent.click(screen.getByRole('button', { name: 'Revisar cambio' }));
  const confirm = await screen.findByRole('button', { name: 'Confirmar reprogramación' });
  expect(rescheduleStaffBooking).not.toHaveBeenCalled();
  fireEvent.click(confirm);
  await waitFor(() => expect(onSaved).toHaveBeenCalledWith(updated));
  expect(rescheduleStaffBooking).toHaveBeenCalledWith(item.bookingId, item.startsAt, destination);
});

it('si el horario se ocupó al revisar, avisa y no pasa al resumen', async () => {
  const day = addDays(businessDate(), 2);
  const item = { bookingId: 'turno', startsAt: `${day}T10:00:00`, clientName: 'Ana', serviceName: 'Facial' };
  const taken = `${day}T15:00:00`;
  let asked = 0;
  // La primera consulta del día muestra el horario; al revisar, ya se ocupó.
  getRescheduleOptions.mockImplementation((id, date) => Promise.resolve({
    booking: item, starts: date === day && asked++ === 0 ? [taken] : [],
  }));

  render(<BookingRescheduleDialog item={item} onClose={vi.fn()} onSaved={vi.fn()} />);
  await waitFor(() => expect(getRescheduleOptions).toHaveBeenCalledTimes(7));
  fireEvent.click(await screen.findByRole('button', { name: '15:00' }));
  fireEvent.click(screen.getByRole('button', { name: 'Revisar cambio' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('ya no está disponible');
  expect(screen.queryByRole('button', { name: 'Confirmar reprogramación' })).toBeNull();
});
