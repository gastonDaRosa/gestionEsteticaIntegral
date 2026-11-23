import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { getRescheduleOptions, rescheduleStaffBooking } from '../../../api/bookingsApi.js';
import BookingRescheduleDialog from './BookingRescheduleDialog.jsx';

vi.mock('../../../api/bookingsApi.js', () => ({
  getRescheduleOptions: vi.fn(),
  rescheduleStaffBooking: vi.fn(),
}));

it('revalida el horario antes del resumen y confirma con el horario original', async () => {
  const item = { bookingId: 'turno', startsAt: '2099-08-20T10:00:00',
    clientName: 'Cliente de prueba', serviceName: 'Tratamiento de prueba' };
  const destination = '2099-08-20T12:00:00';
  const updated = { booking: { ...item, startsAt: destination }, noticeQueued: true };
  getRescheduleOptions.mockResolvedValue({ booking: item, starts: [destination] });
  rescheduleStaffBooking.mockResolvedValue(updated);
  const onSaved = vi.fn();

  render(<BookingRescheduleDialog item={item} onClose={vi.fn()} onSaved={onSaved} />);
  fireEvent.change(await screen.findByLabelText('Nuevo horario'), { target: { value: destination } });
  fireEvent.click(screen.getByRole('button', { name: 'Revisar cambio' }));
  const confirm = await screen.findByRole('button', { name: 'Confirmar reprogramación' });
  expect(getRescheduleOptions).toHaveBeenCalledTimes(2);
  expect(rescheduleStaffBooking).not.toHaveBeenCalled();
  fireEvent.click(confirm);
  await waitFor(() => expect(onSaved).toHaveBeenCalledWith(updated));
  expect(rescheduleStaffBooking).toHaveBeenCalledWith(item.bookingId, item.startsAt, destination);
});
