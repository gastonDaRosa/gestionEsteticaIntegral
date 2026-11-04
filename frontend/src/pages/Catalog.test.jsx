import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import CatalogPage from './CatalogPage.jsx';
import CatalogDetailPage from './CatalogDetailPage.jsx';
import { getPublicService, getPublicServices, getServiceAvailability,
  getServiceProfessionals } from '../api/catalogApi.js';
import { getBookingPreview, requestBooking } from '../api/bookingsApi.js';

vi.mock('../api/catalogApi.js', () => ({
  getPublicService: vi.fn(), getPublicServices: vi.fn(), getServiceAvailability: vi.fn(),
  getServiceProfessionals: vi.fn(),
}));
vi.mock('../api/bookingsApi.js', () => ({ getBookingPreview: vi.fn(), requestBooking: vi.fn() }));
const service = { id: 'service-1', name: 'Facial', description: 'Cuidado facial',
  conditions: 'Asistir sin maquillaje', durationMinutes: 60, currentPrice: 1000, currentDeposit: 200 };
const slot = { professionalServiceId: 'offer-1', professionalName: 'Leniza',
  startsAt: '2026-11-20T10:00:00', endsAt: '2026-11-20T11:00:00' };
function Destination() { const location = useLocation(); return <p>Destino: {location.search}</p>; }
function open(path = '/tratamientos/service-1') {
  return render(<MemoryRouter initialEntries={[path]}><Routes>
    <Route path="/tratamientos" element={<CatalogPage kind="treatment" />} />
    <Route path="/tratamientos/:id" element={<CatalogDetailPage kind="treatment" />} />
    <Route path="/reservar" element={<Destination />} />
  </Routes></MemoryRouter>);
}
beforeEach(() => {
  getPublicService.mockResolvedValue(service);
  getPublicServices.mockResolvedValue([service]);
  getServiceAvailability.mockResolvedValue([slot]);
  getServiceProfessionals.mockResolvedValue([{ professionalServiceId: 'offer-1', name: 'Leniza' }]);
  getBookingPreview.mockResolvedValue({});
});
afterEach(() => vi.resetAllMocks());
async function consult() {
  await screen.findByRole('heading', { name: 'Facial' });
  fireEvent.click(screen.getByRole('button', { name: 'Consultar horarios' }));
}
it('permite navegar del listado al detalle sin autenticación', async () => {
  open('/tratamientos');
  fireEvent.click(await screen.findByRole('link', { name: /Ver detalle y disponibilidad/ }));
  expect(await screen.findByText('Asistir sin maquillaje')).toBeTruthy();
  expect(screen.getByText('60 minutos')).toBeTruthy();
});
it('muestra catálogo vacío y permite reintentar errores', async () => {
  getPublicServices.mockRejectedValueOnce(new Error('network')).mockResolvedValueOnce([]);
  open('/tratamientos');
  expect(await screen.findByRole('alert')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }));
  expect(await screen.findByText('No hay tratamientos publicados')).toBeTruthy();
});
it('conserva el horario al continuar hacia CU02 sin crear reservas', async () => {
  open(); await consult();
  fireEvent.click(await screen.findByRole('button', { name: '10:00 · Leniza' }));
  expect(await screen.findByText(/Destino:/)).toHaveTextContent('professionalServiceId=offer-1');
  expect(screen.getByText(/Destino:/)).toHaveTextContent('startsAt=2026-11-20T10%3A00%3A00');
  expect(getBookingPreview).toHaveBeenCalledWith('offer-1', slot.startsAt, expect.any(AbortSignal));
  expect(requestBooking).not.toHaveBeenCalled();
});
it('revalida un horario ocupado y actualiza las opciones', async () => {
  getBookingPreview.mockRejectedValue({ status: 409 });
  getServiceAvailability.mockResolvedValueOnce([slot]).mockResolvedValueOnce([]);
  open(); await consult();
  fireEvent.click(await screen.findByRole('button', { name: '10:00 · Leniza' }));
  expect(await screen.findByText(/El horario seleccionado ya no está disponible/)).toBeTruthy();
  expect(screen.queryByRole('button', { name: '10:00 · Leniza' })).toBeNull();
  expect(requestBooking).not.toHaveBeenCalled();
});
it('permite reintentar errores de disponibilidad y consultar días sin horarios', async () => {
  getServiceAvailability.mockRejectedValueOnce(new Error('network')).mockResolvedValueOnce([]);
  open(); await consult();
  expect(await screen.findByText(/No pudimos consultar la disponibilidad/)).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Reintentar consulta' }));
  expect(await screen.findByText(/No hay horarios disponibles para este día/)).toBeTruthy();
});
it('impide continuar si el servicio fue desactivado', async () => {
  getPublicService.mockRejectedValue({ status: 404 });
  open();
  expect(await screen.findByText('El servicio ya no se encuentra disponible.')).toBeTruthy();
  expect(screen.queryByRole('button', { name: 'Consultar horarios' })).toBeNull();
  fireEvent.click(screen.getByRole('link', { name: 'Volver a tratamientos' }));
  await waitFor(() => expect(getPublicServices).toHaveBeenCalled());
});
