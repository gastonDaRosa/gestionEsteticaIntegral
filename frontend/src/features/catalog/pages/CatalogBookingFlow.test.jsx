import { afterEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import CatalogPage from './CatalogPage.jsx';
import CatalogDetailPage from './CatalogDetailPage.jsx';
import BookingPage from '../../booking/pages/BookingPage.jsx';
import { getPublicService, getPublicServices, getServiceAvailability,
  getServiceProfessionals } from '../../../api/catalogApi.js';
import { getBookingPreview } from '../../../api/bookingsApi.js';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { addDays, businessDate } from '../../../utils/dates.js';

vi.mock('../../../api/catalogApi.js', () => ({
  getServiceAvailability: vi.fn(), getServiceProfessionals: vi.fn(),
  getPublicService: vi.fn(), getPublicServices: vi.fn(),
}));
vi.mock('../../../api/bookingsApi.js', () => ({
  getBookingPreview: vi.fn(), requestBooking: vi.fn(), startMercadoPagoCheckout: vi.fn(),
  getBankTransferSettings: vi.fn(() => Promise.resolve({ configured: true })),
}));
vi.mock('../../../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));

const serviceId = '123e4567-e89b-42d3-a456-426614174000';
const offeringId = '223e4567-e89b-42d3-a456-426614174000';
const day = addDays(businessDate(), 2);
const service = { id: serviceId, name: 'Facial', durationMinutes: 60,
  currentPrice: 1000, currentDeposit: 200, status: 'PUBLISHED' };
const slot = { professionalServiceId: offeringId, professionalName: 'Leniza',
  startsAt: `${day}T10:00:00`, endsAt: `${day}T11:00:00` };

afterEach(() => vi.clearAllMocks());

it('lleva desde tratamientos al horario y al resumen de la reserva en tres toques', async () => {
  useAuth.mockReturnValue({ isAuthenticated: true, endSession: vi.fn() });
  getPublicServices.mockResolvedValue([service]);
  getPublicService.mockResolvedValue(service);
  getServiceProfessionals.mockResolvedValue([{ professionalServiceId: offeringId, name: 'Leniza' }]);
  getServiceAvailability.mockImplementation((id, date) => Promise.resolve(date === day ? [slot] : []));
  getBookingPreview.mockResolvedValue({ ...slot, serviceName: service.name,
    durationMinutes: 60, price: 1000, deposit: 200 });

  render(<MemoryRouter initialEntries={['/tratamientos']}><Routes>
    <Route path="/tratamientos" element={<CatalogPage kind="treatment" />} />
    <Route path="/tratamientos/:id" element={<CatalogDetailPage kind="treatment" />} />
    <Route path="/reservar" element={<BookingPage />} />
  </Routes></MemoryRouter>);

  fireEvent.click(await screen.findByRole('link', { name: 'Facial' }));
  fireEvent.click(await screen.findByRole('button', { name: '10:00' }));
  fireEvent.click(screen.getByRole('button', { name: 'Continuar' }));
  expect(await screen.findByRole('heading', { level: 1, name: 'Confirmá tu turno' })).toBeTruthy();
  expect(await screen.findByRole('button', { name: 'Reservar turno' })).toBeTruthy();
  expect(getBookingPreview).toHaveBeenCalledWith(offeringId, slot.startsAt, expect.anything());
});
