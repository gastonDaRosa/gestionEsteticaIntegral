import { afterEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import CatalogPage from './CatalogPage.jsx';
import CatalogDetailPage from './CatalogDetailPage.jsx';
import BookingPage from './BookingPage.jsx';
import { getPublicService, getPublicServices, getServiceAvailability,
  getServiceProfessionals } from '../api/catalogApi.js';
import { getBookingPreview } from '../api/bookingsApi.js';
import { useAuth } from '../auth/AuthContext.jsx';

vi.mock('../api/catalogApi.js', () => ({
  getServiceAvailability: vi.fn(), getServiceProfessionals: vi.fn(),
  getPublicService: vi.fn(), getPublicServices: vi.fn(),
}));
vi.mock('../api/bookingsApi.js', () => ({
  getBookingPreview: vi.fn(), requestBooking: vi.fn(), startMercadoPagoCheckout: vi.fn(),
}));
vi.mock('../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));

const serviceId = '123e4567-e89b-42d3-a456-426614174000';
const offeringId = '223e4567-e89b-42d3-a456-426614174000';
const otherOfferingId = '323e4567-e89b-42d3-a456-426614174000';
const service = { id: serviceId, name: 'Facial', durationMinutes: 60,
  currentPrice: 1000, currentDeposit: 200, status: 'PUBLISHED' };
const slot = { professionalServiceId: offeringId, professionalName: 'Leniza',
  startsAt: '2035-06-08T10:00:00', endsAt: '2035-06-08T11:00:00' };

afterEach(() => vi.resetAllMocks());

it('lleva desde tratamientos al horario real y al resumen de reserva del cliente', async () => {
  useAuth.mockReturnValue({ isAuthenticated: true, endSession: vi.fn() });
  getPublicServices.mockResolvedValue([service]);
  getPublicService.mockResolvedValue(service);
  getServiceProfessionals.mockResolvedValue([
    { professionalServiceId: otherOfferingId, name: 'Ana' },
    { professionalServiceId: offeringId, name: 'Leniza' },
  ]);
  getServiceAvailability.mockResolvedValue([
    { professionalServiceId: otherOfferingId, professionalName: 'Ana',
      startsAt: '2035-06-08T11:00:00', endsAt: '2035-06-08T12:00:00' },
    slot,
  ]);
  getBookingPreview.mockResolvedValue({ ...slot, serviceName: service.name,
    durationMinutes: 60, price: 1000, deposit: 200 });

  render(<MemoryRouter initialEntries={['/tratamientos']}><Routes>
    <Route path="/tratamientos" element={<CatalogPage kind="treatment" />} />
    <Route path="/tratamientos/:id" element={<CatalogDetailPage kind="treatment" />} />
    <Route path="/reservar" element={<BookingPage />} />
  </Routes></MemoryRouter>);

  fireEvent.click(await screen.findByRole('link', { name: /Ver detalle y disponibilidad/ }));
  expect(await screen.findByRole('combobox', { name: 'Profesional' })).toBeTruthy();
  expect(screen.queryByRole('link', { name: 'Elegir horario' })).toBeNull();
  fireEvent.change(screen.getByRole('combobox', { name: 'Profesional' }),
    { target: { value: offeringId } });
  fireEvent.click(screen.getByRole('button', { name: 'Consultar horarios' }));
  expect(await screen.findByRole('button', { name: '10:00 · Leniza' })).toBeTruthy();
  expect(screen.queryByRole('button', { name: '11:00 · Ana' })).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: '10:00 · Leniza' }));
  expect(await screen.findByRole('heading', { name: 'Resumen del turno' })).toBeTruthy();
  expect(screen.getByRole('button', { name: 'Solicitar este turno' })).toBeTruthy();
  expect(getBookingPreview).toHaveBeenCalledWith(offeringId, slot.startsAt, expect.anything());
});
