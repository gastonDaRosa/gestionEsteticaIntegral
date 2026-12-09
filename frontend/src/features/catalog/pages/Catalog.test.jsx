import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import CatalogPage from './CatalogPage.jsx';
import CatalogDetailPage from './CatalogDetailPage.jsx';
import { getPublicService, getPublicServices, getServiceAvailability,
  getServiceProfessionals } from '../../../api/catalogApi.js';
import { getBookingPreview, requestBooking } from '../../../api/bookingsApi.js';
import { addDays, businessDate } from '../../../utils/dates.js';

vi.mock('../../../api/catalogApi.js', () => ({
  getPublicService: vi.fn(), getPublicServices: vi.fn(), getServiceAvailability: vi.fn(),
  getServiceProfessionals: vi.fn(),
}));
vi.mock('../../../api/bookingsApi.js', () => ({ getBookingPreview: vi.fn(), requestBooking: vi.fn() }));

const today = businessDate();
const tomorrow = addDays(today, 1);
const service = { id: 'service-1', name: 'Facial', description: 'Cuidado facial',
  conditions: 'Asistir sin maquillaje', durationMinutes: 60, currentPrice: 1000, currentDeposit: 200 };
const slot = (date, time, professionalServiceId = 'offer-1', professionalName = 'Leniza') => ({
  professionalServiceId, professionalName, startsAt: `${date}T${time}:00` });

function Destination() { const location = useLocation(); return <p>Destino: {location.search}</p>; }
function open(path = '/tratamientos/service-1') {
  return render(<MemoryRouter initialEntries={[path]}><Routes>
    <Route path="/tratamientos" element={<CatalogPage kind="treatment" />} />
    <Route path="/tratamientos/:id" element={<CatalogDetailPage kind="treatment" />} />
    <Route path="/reservar" element={<Destination />} />
  </Routes></MemoryRouter>);
}
/** Solo mañana tiene horarios; el resto de la semana está vacío. */
function availability(slotsByDate) {
  getServiceAvailability.mockImplementation((id, date) => Promise.resolve(slotsByDate[date] || []));
}

beforeEach(() => {
  getPublicService.mockResolvedValue(service);
  getPublicServices.mockResolvedValue([service, { ...service, id: 'service-2', name: 'Depilación láser',
    description: 'Piernas', currentDeposit: 0 }]);
  getServiceProfessionals.mockResolvedValue([{ professionalServiceId: 'offer-1', name: 'Leniza' }]);
  availability({ [tomorrow]: [slot(tomorrow, '10:00'), slot(tomorrow, '15:00')] });
  getBookingPreview.mockResolvedValue({});
});
afterEach(() => vi.resetAllMocks());

it('lista los tratamientos con su seña y permite buscarlos sin tildes', async () => {
  open('/tratamientos');
  expect(await screen.findByRole('link', { name: 'Facial' })).toBeTruthy();
  expect(screen.getByText(/seña \$\s200/)).toBeTruthy();
  expect(screen.getByText(/sin seña/)).toBeTruthy();
  fireEvent.change(screen.getByRole('searchbox', { name: 'Buscar tratamiento' }), { target: { value: 'depilacion' } });
  expect(screen.queryByRole('link', { name: 'Facial' })).toBeNull();
  expect(screen.getByRole('link', { name: 'Depilación láser' })).toBeTruthy();
  fireEvent.change(screen.getByRole('searchbox', { name: 'Buscar tratamiento' }), { target: { value: 'uñas' } });
  expect(screen.getByRole('status')).toHaveTextContent('No encontramos tratamientos');
});

it('muestra catálogo vacío y permite reintentar errores', async () => {
  getPublicServices.mockReset();
  getPublicServices.mockRejectedValueOnce(new Error('network')).mockResolvedValueOnce([]);
  open('/tratamientos');
  expect(await screen.findByRole('alert')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }));
  expect(await screen.findByText('No hay tratamientos publicados')).toBeTruthy();
});

it('abre el detalle con las condiciones y marca los días con lugar', async () => {
  open('/tratamientos');
  fireEvent.click(await screen.findByRole('link', { name: 'Facial' }));
  expect(await screen.findByRole('heading', { level: 1, name: 'Facial' })).toBeTruthy();
  expect(screen.getByText('Asistir sin maquillaje')).toBeTruthy();
  const days = screen.getByRole('group', { name: 'Días' });
  await waitFor(() => expect(within(days).getByRole('button', { name: /2 horarios/ })).toBeTruthy());
  // Se elige solo el primer día con lugar.
  expect(within(days).getByRole('button', { name: /2 horarios/ })).toHaveAttribute('aria-pressed', 'true');
  expect(within(days).getAllByRole('button', { name: /sin horarios/ }).length).toBe(6);
  expect(getServiceAvailability).toHaveBeenCalledTimes(7);
  // Con un solo profesional no se pregunta con quién.
  expect(screen.queryByRole('group', { name: 'Profesional' })).toBeNull();
  expect(screen.getByRole('group', { name: 'Mañana' })).toBeTruthy();
  expect(screen.getByRole('group', { name: 'Tarde' })).toBeTruthy();
});

it('conserva el horario al continuar sin crear reservas', async () => {
  open();
  fireEvent.click(await screen.findByRole('button', { name: '10:00' }));
  const bar = screen.getByRole('region', { name: 'Horario elegido' });
  expect(bar).toHaveTextContent('10:00');
  expect(bar).toHaveTextContent('con Leniza');
  fireEvent.click(within(bar).getByRole('button', { name: 'Continuar' }));
  expect(await screen.findByText(/Destino:/)).toHaveTextContent('professionalServiceId=offer-1');
  expect(screen.getByText(/Destino:/)).toHaveTextContent(`startsAt=${tomorrow}T10%3A00%3A00`);
  expect(getBookingPreview).toHaveBeenCalledWith('offer-1', `${tomorrow}T10:00:00`, expect.any(AbortSignal));
  expect(requestBooking).not.toHaveBeenCalled();
});

it('con "Cualquiera" muestra cada hora una vez y permite filtrar por profesional', async () => {
  getServiceProfessionals.mockResolvedValue([{ professionalServiceId: 'offer-1', name: 'Leniza' },
    { professionalServiceId: 'offer-2', name: 'Ana' }]);
  availability({ [tomorrow]: [slot(tomorrow, '10:00'), slot(tomorrow, '10:00', 'offer-2', 'Ana'),
    slot(tomorrow, '11:00', 'offer-2', 'Ana')] });
  open();
  const professionals = await screen.findByRole('group', { name: 'Profesional' });
  expect(within(professionals).getByRole('button', { name: 'Cualquiera' })).toHaveAttribute('aria-pressed', 'true');
  expect(await screen.findAllByRole('button', { name: '10:00' })).toHaveLength(1);
  fireEvent.click(within(professionals).getByRole('button', { name: 'Leniza' }));
  expect(screen.queryByRole('button', { name: '11:00' })).toBeNull();
  fireEvent.click(within(professionals).getByRole('button', { name: 'Ana' }));
  fireEvent.click(screen.getByRole('button', { name: '11:00' }));
  expect(screen.getByRole('region', { name: 'Horario elegido' })).toHaveTextContent('con Ana');
});

it('revalida un horario ocupado y actualiza las opciones', async () => {
  getBookingPreview.mockRejectedValue({ status: 409 });
  open();
  fireEvent.click(await screen.findByRole('button', { name: '10:00' }));
  availability({ [tomorrow]: [slot(tomorrow, '15:00')] });
  fireEvent.click(screen.getByRole('button', { name: 'Continuar' }));
  expect(await screen.findByText('Ese horario se acaba de ocupar. Elegí otro.')).toBeTruthy();
  await waitFor(() => expect(screen.queryByRole('button', { name: '10:00' })).toBeNull());
  expect(screen.getByRole('button', { name: 'Continuar' })).toBeDisabled();
  expect(requestBooking).not.toHaveBeenCalled();
});

it('permite reintentar los días que fallaron', async () => {
  getServiceAvailability.mockRejectedValue(new Error('network'));
  open();
  expect(await screen.findByText('No pudimos consultar algunos días.')).toBeTruthy();
  availability({ [tomorrow]: [slot(tomorrow, '10:00')] });
  fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }));
  expect(await screen.findByRole('button', { name: '10:00' })).toBeTruthy();
  expect(screen.queryByText('No pudimos consultar algunos días.')).toBeNull();
});

it('pasa a la semana siguiente y vuelve', async () => {
  open();
  await screen.findByRole('button', { name: '10:00' });
  expect(screen.getByRole('button', { name: 'Días anteriores' })).toBeDisabled();
  fireEvent.click(screen.getByRole('button', { name: 'Días siguientes' }));
  await waitFor(() => expect(getServiceAvailability).toHaveBeenCalledWith('service-1', addDays(today, 7), expect.anything()));
  expect(await screen.findByText(/No quedan horarios este día/)).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Días anteriores' }));
  expect(await screen.findByRole('button', { name: '10:00' })).toBeTruthy();
});

it('impide continuar si el servicio fue desactivado', async () => {
  getPublicService.mockRejectedValue({ status: 404 });
  open();
  expect(await screen.findByText('El servicio ya no se encuentra disponible.')).toBeTruthy();
  expect(screen.queryByRole('button', { name: 'Continuar' })).toBeNull();
  fireEvent.click(screen.getByRole('link', { name: 'Volver a tratamientos' }));
  await waitFor(() => expect(getPublicServices).toHaveBeenCalled());
});
