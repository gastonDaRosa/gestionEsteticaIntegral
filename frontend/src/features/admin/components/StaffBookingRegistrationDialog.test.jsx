import { beforeEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import StaffBookingRegistrationDialog from './StaffBookingRegistrationDialog.jsx';
import {
  createBookingClient, listBookingOfferings, listBookingStarts, previewStaffBooking,
  registerStaffBooking, searchBookingClients,
} from '../../../api/staffBookingRegistrationApi.js';

vi.mock('../../../api/staffBookingRegistrationApi.js', () => ({
  createBookingClient: vi.fn(), listBookingOfferings: vi.fn(), listBookingStarts: vi.fn(),
  previewStaffBooking: vi.fn(), registerStaffBooking: vi.fn(), searchBookingClients: vi.fn(),
}));

const customer = { id: 'client', name: 'Ana Pérez', phone: '099123456' };
const offering = { id: 'offering', serviceName: 'Facial', professionalName: 'Leniza' };
const start = '2035-08-08T10:00:00';
const preview = {
  clientName: customer.name, offering, startsAt: start, endsAt: '2035-08-08T11:00:00',
  price: 1000, requiredPayment: 200, conditionsVersion: 1,
};

beforeEach(() => {
  vi.resetAllMocks();
  searchBookingClients.mockResolvedValue([customer]);
  listBookingOfferings.mockResolvedValue([offering]);
  listBookingStarts.mockResolvedValue([start]);
  previewStaffBooking.mockResolvedValue(preview);
});

async function search() {
  fireEvent.change(screen.getByLabelText(/Buscar cliente/), { target: { value: 'Ana Pérez' } });
  fireEvent.click(screen.getByRole('button', { name: 'Buscar' }));
}

async function reviewSlot() {
  await screen.findByRole('option', { name: 'Facial · Leniza' });
  fireEvent.change(screen.getByLabelText('Servicio y profesional'), { target: { value: offering.id } });
  // Misma tira de días y horarios que la reserva de la clienta.
  expect(await screen.findByRole('group', { name: 'Días' })).toBeTruthy();
  fireEvent.click((await screen.findAllByRole('button', { name: '10:00' }))[0]);
  fireEvent.click(screen.getByRole('button', { name: 'Revisar reserva' }));
  await screen.findByText('Importe requerido al confirmar');
}

it('pide confirmar el efectivo recibido y registra el resumen aprobado', async () => {
  const result = { bookingId: 'booking', startsAt: start, status: 'CONFIRMED', paymentStatus: 'APPROVED' };
  registerStaffBooking.mockResolvedValue(result);
  const onSaved = vi.fn();
  render(<StaffBookingRegistrationDialog onClose={vi.fn()} onSaved={onSaved} />);

  await search();
  fireEvent.click(await screen.findByRole('button', { name: /Ana Pérez · 099123456/ }));
  await reviewSlot();
  expect(screen.getByRole('button', { name: 'Confirmar reserva' })).toBeDisabled();
  fireEvent.click(screen.getByRole('checkbox', { name: /Confirmo que recibí/ }));
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar reserva' }));

  await waitFor(() => expect(onSaved).toHaveBeenCalledWith(result));
  expect(registerStaffBooking).toHaveBeenCalledWith(expect.objectContaining({
    clientId: customer.id, offeringId: offering.id, startsAt: start, conditionsVersion: 1,
    cashReceived: true, requestKey: expect.any(String),
  }));
});

it('conserva el cliente dado de alta si se ocupa el horario antes de confirmar', async () => {
  searchBookingClients.mockResolvedValue([]);
  createBookingClient.mockResolvedValue(customer);
  previewStaffBooking.mockResolvedValue({ ...preview, requiredPayment: 0 });
  registerStaffBooking.mockRejectedValue(Object.assign(new Error('El horario ya está ocupado'), {
    code: 'SLOT_UNAVAILABLE', status: 409,
  }));
  const onSaved = vi.fn();
  render(<StaffBookingRegistrationDialog onClose={vi.fn()} onSaved={onSaved} />);

  await search();
  fireEvent.click(await screen.findByRole('button', { name: 'Registrar un cliente nuevo' }));
  fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Ana' } });
  fireEvent.change(screen.getByLabelText('Teléfono'), { target: { value: '099123456' } });
  fireEvent.click(screen.getByRole('button', { name: 'Guardar cliente' }));
  await reviewSlot();
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar reserva' }));

  expect(await screen.findByRole('alert')).toHaveTextContent('El horario ya está ocupado');
  expect(screen.getByRole('status')).toHaveTextContent('El cliente ya está guardado');
  expect((await screen.findAllByRole('button', { name: '10:00' })).length).toBeGreaterThan(0);
  expect(screen.getByRole('button', { name: 'Revisar reserva' })).toBeDisabled();
  expect(createBookingClient).toHaveBeenCalledTimes(1);
  expect(onSaved).not.toHaveBeenCalled();
});

it('busca mientras se escribe, una sola vez cuando se deja de escribir', async () => {
  render(<StaffBookingRegistrationDialog onClose={vi.fn()} onSaved={vi.fn()} />);
  const input = screen.getByLabelText(/Buscar cliente/);
  fireEvent.change(input, { target: { value: 'A' } });
  fireEvent.change(input, { target: { value: 'An' } });
  fireEvent.change(input, { target: { value: 'Ana' } });
  expect(await screen.findByRole('button', { name: 'Ana Pérez · 099123456' })).toBeTruthy();
  expect(searchBookingClients).toHaveBeenCalledTimes(1);
  expect(searchBookingClients).toHaveBeenCalledWith('Ana', expect.any(AbortSignal));

  // Al cambiar el texto vuelve a buscar con el nuevo.
  searchBookingClients.mockResolvedValue([]);
  fireEvent.change(input, { target: { value: 'Bea' } });
  expect(await screen.findByText('No encontramos a nadie con esos datos.')).toBeTruthy();
  expect(searchBookingClients).toHaveBeenLastCalledWith('Bea', expect.any(AbortSignal));
});

it('con menos de dos letras no busca ni muestra resultados', async () => {
  render(<StaffBookingRegistrationDialog onClose={vi.fn()} onSaved={vi.fn()} />);
  const input = screen.getByLabelText(/Buscar cliente/);
  fireEvent.change(input, { target: { value: 'Ana' } });
  expect(await screen.findByRole('list', { name: 'Clientes encontrados' })).toBeTruthy();
  fireEvent.change(input, { target: { value: 'A' } });
  expect(screen.queryByRole('list', { name: 'Clientes encontrados' })).toBeNull();
  await new Promise((resolve) => { setTimeout(resolve, 400); });
  expect(searchBookingClients).toHaveBeenCalledTimes(1);
  expect(screen.getByRole('button', { name: 'Buscar' })).toBeDisabled();
});

it('el botón Buscar busca sin esperar y muestra el error si falla', async () => {
  searchBookingClients.mockRejectedValueOnce(new Error('No pudimos buscar clientes.'));
  render(<StaffBookingRegistrationDialog onClose={vi.fn()} onSaved={vi.fn()} />);
  fireEvent.change(screen.getByLabelText(/Buscar cliente/), { target: { value: 'Ana' } });
  fireEvent.click(screen.getByRole('button', { name: 'Buscar' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('No pudimos buscar clientes.');
  fireEvent.click(screen.getByRole('button', { name: 'Buscar' }));
  expect(await screen.findByRole('button', { name: 'Ana Pérez · 099123456' })).toBeTruthy();
  expect(searchBookingClients).toHaveBeenCalledTimes(2);
});

it('registra un cliente nuevo con la cédula opcional', async () => {
  searchBookingClients.mockResolvedValue([]);
  createBookingClient.mockResolvedValue({ id: 'nuevo', name: 'Carla Pérez' });
  render(<StaffBookingRegistrationDialog onClose={vi.fn()} onSaved={vi.fn()} />);
  fireEvent.change(screen.getByLabelText(/Buscar cliente/), { target: { value: 'Carla' } });
  fireEvent.click(await screen.findByRole('button', { name: 'Registrar un cliente nuevo' }));
  fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Carla' } });
  fireEvent.change(screen.getByLabelText('Correo'), { target: { value: 'carla@example.test' } });
  fireEvent.change(screen.getByLabelText(/Cédula de identidad/), { target: { value: '1.234.567-8' } });
  fireEvent.click(screen.getByRole('button', { name: 'Guardar cliente' }));
  await waitFor(() => expect(createBookingClient).toHaveBeenCalledWith(expect.objectContaining({
    firstName: 'Carla', email: 'carla@example.test', identityDocument: '1.234.567-8', phone: null, lastName: null,
  })));
});
