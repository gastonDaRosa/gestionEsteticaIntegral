import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import AdminProfessionalsPage from './AdminProfessionalsPage.jsx';
import { centerSummary } from '../professionalAvailability.js';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { listServices } from '../../../api/servicesApi.js';
import { getAgenda } from '../../../api/agendaApi.js';
import {
  addProfessionalWeeklySlot, addServiceDatedWindow, addServiceWeeklyWindow,
  assignProfessionalService, changeProfessionalServiceMode, createProfessional,
  deleteProfessionalWeeklySlot, deleteServiceDatedWindow, deleteServiceWeeklyWindow,
  removeProfessionalService,
  listEligibleStaff, listProfessionals, publishServiceDatedWindow,
  publishServiceWeeklyWindow, updateServiceDatedWindow, updateServiceWeeklyWindow,
} from '../../../api/professionalsApi.js';

vi.mock('../../../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('../../../api/servicesApi.js', () => ({ listServices: vi.fn() }));
vi.mock('../../../api/agendaApi.js', () => ({ getAgenda: vi.fn() }));
vi.mock('../../../api/professionalsApi.js', () => ({
  addProfessionalWeeklySlot: vi.fn(), addServiceDatedWindow: vi.fn(),
  addServiceWeeklyWindow: vi.fn(), assignProfessionalService: vi.fn(),
  changeProfessionalServiceMode: vi.fn(), createProfessional: vi.fn(),
  deleteProfessionalWeeklySlot: vi.fn(),
  deleteServiceDatedWindow: vi.fn(), deleteServiceWeeklyWindow: vi.fn(),
  removeProfessionalService: vi.fn(),
  listEligibleStaff: vi.fn(), listProfessionals: vi.fn(),
  publishServiceDatedWindow: vi.fn(), publishServiceWeeklyWindow: vi.fn(),
  updateServiceDatedWindow: vi.fn(), updateServiceWeeklyWindow: vi.fn(),
}));

let profiles;
let eligible;
const services = [
  { id: 'service-1', name: 'Corte', durationMinutes: 45, status: 'PUBLISHED' },
  { id: 'service-2', name: 'Depilación', durationMinutes: 60, status: 'PUBLISHED' },
];
const profile = (id, name, ownServices = []) => ({
  id, name, services: ownServices, weeklySlots: [],
});
const offering = (id, serviceId, serviceName, availabilityMode = 'SPECIFIC_WINDOWS') => ({
  id, serviceId, serviceName, enabled: true, availabilityMode,
  weeklyWindows: [], datedWindows: [],
});

beforeEach(() => {
  vi.resetAllMocks();
  profiles = [profile('professional-1', 'Leniza')];
  eligible = [];
  useAuth.mockReturnValue({ isAuthenticated: true, role: 'ADMIN', endSession: vi.fn() });
  listProfessionals.mockImplementation(async () => structuredClone(profiles));
  listEligibleStaff.mockImplementation(async () => structuredClone(eligible));
  listServices.mockResolvedValue(services);
  getAgenda.mockResolvedValue({ version: 1, definition: { weeklySlots: [
    { weekday: 1, startTime: '09:00:00', endTime: '17:00:00' },
  ] } });
  createProfessional.mockImplementation(async (data) => {
    const created = profile('professional-new', data.name);
    profiles.push(created);
    eligible = [];
    return created;
  });
  assignProfessionalService.mockImplementation(async (professionalId, serviceId, mode) => {
    const service = services.find((item) => item.id === serviceId);
    const result = offering('offering-' + serviceId, serviceId, service.name, mode);
    profiles.find((item) => item.id === professionalId).services.push(result);
    return result;
  });
  changeProfessionalServiceMode.mockImplementation(async (_, offeringId, mode) => {
    const result = profiles.flatMap((item) => item.services).find((item) => item.id === offeringId);
    if (result.availabilityMode === 'SPECIFIC_WINDOWS') {
      result.weeklyWindows.forEach((window) => { window.published = false; });
      result.datedWindows.forEach((window) => { window.published = false; });
    }
    result.availabilityMode = mode;
    return result;
  });
  removeProfessionalService.mockImplementation(async (_, offeringId) => {
    const result = profiles.flatMap((item) => item.services).find((item) => item.id === offeringId);
    result.enabled = false;
    return result;
  });
  addServiceWeeklyWindow.mockImplementation(async (professionalId, offeringId, data) => {
    const window = { id: 'weekly-1', ...data, published: true };
    profiles.find((item) => item.id === professionalId).services
      .find((item) => item.id === offeringId).weeklyWindows.push(window);
    return window;
  });
  addServiceDatedWindow.mockImplementation(async (professionalId, offeringId, data) => {
    const window = { id: 'dated-1', ...data, published: true };
    profiles.find((item) => item.id === professionalId).services
      .find((item) => item.id === offeringId).datedWindows.push(window);
    return window;
  });
  deleteServiceWeeklyWindow.mockImplementation(async (_, offeringId, windowId) => {
    const result = profiles.flatMap((item) => item.services).find((item) => item.id === offeringId);
    result.weeklyWindows = result.weeklyWindows.filter((window) => window.id !== windowId);
    return null;
  });
  deleteServiceDatedWindow.mockImplementation(async (_, offeringId, windowId) => {
    const result = profiles.flatMap((item) => item.services).find((item) => item.id === offeringId);
    result.datedWindows = result.datedWindows.filter((window) => window.id !== windowId);
    return null;
  });
  deleteProfessionalWeeklySlot.mockImplementation(async (professionalId, slotId) => {
    const professional = profiles.find((item) => item.id === professionalId);
    professional.weeklySlots = professional.weeklySlots.filter((slot) => slot.id !== slotId);
    return null;
  });
  publishServiceWeeklyWindow.mockImplementation(async (_, offeringId, windowId, published) => {
    profiles.flatMap((item) => item.services).find((item) => item.id === offeringId)
      .weeklyWindows.find((item) => item.id === windowId).published = published;
  });
  publishServiceDatedWindow.mockResolvedValue({});
  updateServiceDatedWindow.mockResolvedValue({});
  updateServiceWeeklyWindow.mockResolvedValue({});
  addProfessionalWeeklySlot.mockResolvedValue({});
});
afterEach(() => { vi.restoreAllMocks(); cleanup(); });

function page() {
  return render(<MemoryRouter initialEntries={['/admin/profesionales']}><Routes>
    <Route path="/admin/profesionales" element={<AdminProfessionalsPage />} />
    <Route path="/ingresar" element={<h1>Ingresar</h1>} />
  </Routes></MemoryRouter>);
}

it('no expone la configuración a una cuenta cliente', () => {
  useAuth.mockReturnValue({ isAuthenticated: true, role: 'CUSTOMER' });
  page();
  expect(screen.getByRole('heading', { name: 'Acceso restringido' })).toBeTruthy();
  expect(listProfessionals).not.toHaveBeenCalled();
});

it('muestra cada servicio con sus propios horarios y cambia la lista al elegir profesional', async () => {
  profiles[0].services = [
    offering('offering-1', 'service-1', 'Corte'),
    offering('offering-2', 'service-2', 'Depilación'),
  ];
  profiles.push(profile('professional-2', 'Pablo', [
    offering('offering-3', 'service-1', 'Corte', 'CENTER_HOURS'),
  ]));
  page();
  const corte = await screen.findByRole('article', { name: 'Servicio Corte' });
  const depilacion = screen.getByRole('article', { name: 'Servicio Depilación' });
  fireEvent.change(within(depilacion).getByLabelText('Tipo de franja'), { target: { value: 'dated' } });
  fireEvent.change(within(depilacion).getByLabelText('Fecha'), { target: { value: '2035-06-25' } });
  fireEvent.change(within(depilacion).getByLabelText('Hora de inicio'), { target: { value: '10:00' } });
  fireEvent.change(within(depilacion).getByLabelText('Hora de fin'), { target: { value: '13:00' } });
  fireEvent.click(within(depilacion).getByRole('button', { name: 'Guardar horario' }));
  await screen.findByText('Horario agregado al servicio.');
  expect(addServiceDatedWindow).toHaveBeenCalledWith('professional-1', 'offering-2', {
    startsAt: '2035-06-25T10:00', endsAt: '2035-06-25T13:00',
  });
  expect(within(corte).queryByText(/2035-06-25/)).toBeNull();
  expect(within(screen.getByRole('article', { name: 'Servicio Depilación' }))
    .getByText(/2035-06-25/)).toBeTruthy();
  fireEvent.click(within(screen.getByRole('group', { name: 'Profesional' })).getByRole('button', { name: 'Pablo' }));
  expect(screen.queryByRole('article', { name: 'Servicio Depilación' })).toBeNull();
  expect(screen.getByRole('article', { name: 'Servicio Corte' })).toBeTruthy();
});

it('permite cambiar el modo y recuperar una franja conservada como inactiva', async () => {
  const own = offering('offering-1', 'service-1', 'Corte');
  own.weeklyWindows.push({
    id: 'weekly-1', weekday: 1, startTime: '09:00', endTime: '17:00',
    effectiveFrom: '2035-01-01', effectiveUntil: null, published: true,
  });
  profiles[0].services.push(own);
  page();
  let card = await screen.findByRole('article', { name: 'Servicio Corte' });
  fireEvent.change(within(card).getByLabelText('Tipo de horario de Corte'),
    { target: { value: 'CENTER_HOURS' } });
  await screen.findByText('Tipo de horario actualizado. Las franjas propias se conservaron inactivas.');
  expect(changeProfessionalServiceMode).toHaveBeenCalledWith(
    'professional-1', 'offering-1', 'CENTER_HOURS');
  card = screen.getByRole('article', { name: 'Servicio Corte' });
  expect(within(card).getByText(/Inactivo/)).toBeTruthy();
  fireEvent.change(within(card).getByLabelText('Tipo de horario de Corte'),
    { target: { value: 'SPECIFIC_WINDOWS' } });
  await screen.findByText('Tipo de horario actualizado.');
  card = screen.getByRole('article', { name: 'Servicio Corte' });
  fireEvent.click(within(card).getByRole('button', { name: 'Reactivar' }));
  await screen.findByText('Horario reactivado.');
  expect(publishServiceWeeklyWindow).toHaveBeenCalledWith(
    'professional-1', 'offering-1', 'weekly-1', true);
});

it('crea una regla mensual para la tercera semana y ubica quitar servicio en el encabezado', async () => {
  profiles[0].services.push(offering('offering-1', 'service-1', 'Corte'));
  page();
  let card = await screen.findByRole('article', { name: 'Servicio Corte' });
  expect(within(card).getByRole('button', { name: 'Quitar servicio' })
    .closest('.professional-offering-header')).toBeTruthy();
  fireEvent.change(within(card).getByLabelText('Tipo de franja'), { target: { value: 'monthly' } });
  fireEvent.change(within(card).getByLabelText('Día'), { target: { value: '2' } });
  const occurrence = within(card).getByLabelText('Aparición del día en el mes');
  expect(within(occurrence).getByRole('option', { name: 'Tercer martes' })).toBeTruthy();
  fireEvent.change(occurrence, { target: { value: '3' } });
  fireEvent.change(within(card).getByLabelText('Vigente desde'), { target: { value: '2035-01-01' } });
  fireEvent.change(within(card).getByLabelText('Hora de inicio'), { target: { value: '10:00' } });
  fireEvent.click(within(card).getByRole('button', { name: 'Guardar horario' }));
  expect(within(card).getByRole('alert').textContent).toContain('Completá los campos obligatorios');
  expect(addServiceWeeklyWindow).not.toHaveBeenCalled();
  fireEvent.change(within(card).getByLabelText('Hora de fin'), { target: { value: '13:00' } });
  fireEvent.click(within(card).getByRole('button', { name: 'Guardar horario' }));
  await screen.findByText('Horario agregado al servicio.');
  expect(within(card).getByText('Horario guardado correctamente.')).toBeTruthy();
  expect(addServiceWeeklyWindow).toHaveBeenCalledWith('professional-1', 'offering-1', {
    weekday: 2, weekOfMonth: 3, startTime: '10:00', endTime: '13:00',
    effectiveFrom: '2035-01-01', effectiveUntil: null,
  });
  cleanup();
  page();
  card = await screen.findByRole('article', { name: 'Servicio Corte' });
  expect(within(card).getByLabelText('Tipo de franja').value).toBe('monthly');
  expect(within(card).getByText(/Tercer martes del mes/)).toBeTruthy();
});

it('permite al administrador quitar un servicio y volver a ofrecerlo para asignación', async () => {
  profiles[0].services.push(offering('offering-1', 'service-1', 'Corte', 'CENTER_HOURS'));
  page();
  const card = await screen.findByRole('article', { name: 'Servicio Corte' });
  fireEvent.click(within(card).getByRole('button', { name: 'Quitar servicio' }));
  await screen.findByText('Servicio quitado del profesional. Sus horarios quedaron guardados e inactivos.');
  expect(removeProfessionalService).toHaveBeenCalledWith('professional-1', 'offering-1');
  expect(screen.queryByRole('article', { name: 'Servicio Corte' })).toBeNull();
  expect(within(screen.getByLabelText('Servicio publicado')).getByRole('option', { name: /Corte/ })).toBeTruthy();
});

it('borra una franja y permite agregar una fecha puntual desde la edición mensual', async () => {
  const own = offering('offering-1', 'service-2', 'Depilación');
  own.weeklyWindows.push({
    id: 'weekly-1', weekday: 1, weekOfMonth: 2, startTime: '09:00', endTime: '18:00',
    effectiveFrom: '2035-01-01', effectiveUntil: null, published: false,
  });
  profiles[0].services.push(own);
  page();
  let card = await screen.findByRole('article', { name: 'Servicio Depilación' });
  expect(within(card).getByLabelText('Tipo de franja').value).toBe('monthly');
  fireEvent.click(within(card).getByRole('button', { name: 'Agregar fecha puntual' }));
  expect(within(card).getByLabelText('Tipo de franja').value).toBe('dated');
  fireEvent.change(within(card).getByLabelText('Fecha'), { target: { value: '2035-06-25' } });
  fireEvent.change(within(card).getByLabelText('Hora de inicio'), { target: { value: '10:00' } });
  fireEvent.change(within(card).getByLabelText('Hora de fin'), { target: { value: '13:00' } });
  fireEvent.click(within(card).getByRole('button', { name: 'Guardar horario' }));
  await screen.findByText('Horario agregado al servicio.');
  expect(addServiceDatedWindow).toHaveBeenCalledWith('professional-1', 'offering-1', {
    startsAt: '2035-06-25T10:00', endsAt: '2035-06-25T13:00',
  });
  card = screen.getByRole('article', { name: 'Servicio Depilación' });
  fireEvent.click(within(card).getAllByRole('button', { name: 'Borrar' })[0]);
  expect(deleteServiceWeeklyWindow).not.toHaveBeenCalled();
  fireEvent.click(within(screen.getByRole('dialog', { name: 'Borrar franja' }))
    .getByRole('button', { name: 'Borrar franja' }));
  await screen.findByText('Franja borrada.');
  expect(deleteServiceWeeklyWindow).toHaveBeenCalledWith('professional-1', 'offering-1', 'weekly-1');
  card = screen.getByRole('article', { name: 'Servicio Depilación' });
  expect(within(card).queryByText(/Segundo lunes del mes/)).toBeNull();
  fireEvent.click(within(card).getByRole('button', { name: 'Borrar' }));
  fireEvent.click(screen.getByRole('button', { name: 'Borrar franja' }));
  await waitFor(() => expect(deleteServiceDatedWindow)
    .toHaveBeenCalledWith('professional-1', 'offering-1', 'dated-1'));
});

it('guarda el horario habitual únicamente en el perfil profesional seleccionado', async () => {
  profiles.push(profile('professional-2', 'Pablo'));
  page();
  await screen.findByRole('heading', { level: 2, name: 'Leniza' });
  fireEvent.click(within(screen.getByRole('group', { name: 'Profesional' })).getByRole('button', { name: 'Pablo' }));
  fireEvent.click(screen.getByRole('tab', { name: /Horario habitual/ }));
  expect(screen.getByRole('heading', { name: 'Horario habitual de Pablo' })).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Agregar franja' }));
  const dialog = screen.getByRole('dialog', { name: 'Agregar franja habitual' });
  fireEvent.change(within(dialog).getByLabelText('Día'), { target: { value: '2' } });
  fireEvent.change(within(dialog).getByLabelText('Vigente desde'), { target: { value: '2035-01-01' } });
  fireEvent.change(within(dialog).getByLabelText('Hora de inicio'), { target: { value: '09:00' } });
  fireEvent.change(within(dialog).getByLabelText('Hora de fin'), { target: { value: '12:00' } });
  fireEvent.click(within(dialog).getByRole('button', { name: 'Agregar horario habitual' }));
  await screen.findByText('Horario habitual agregado.');
  expect(addProfessionalWeeklySlot).toHaveBeenCalledWith('professional-2', {
    weekday: 2, startTime: '09:00', endTime: '12:00',
    effectiveFrom: '2035-01-01', effectiveUntil: null,
  });
});

it('borra una franja habitual confirmada y presenta las acciones sin viñetas', async () => {
  profiles[0].weeklySlots = [{ id: 'slot-1', weekday: 1, startTime: '09:00:00',
    endTime: '13:00:00', effectiveFrom: '2035-01-01', effectiveUntil: null, enabled: true }];
  page();
  fireEvent.click(await screen.findByRole('tab', { name: /Horario habitual/ }));
  const list = screen.getByRole('list', { name: 'Horario habitual' });
  expect(list.classList.contains('professional-slot-list')).toBe(true);
  fireEvent.click(within(list).getByRole('button', { name: 'Borrar' }));
  const dialog = screen.getByRole('dialog', { name: 'Borrar horario habitual' });
  fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));
  expect(screen.queryByRole('dialog')).toBeNull();
  expect(deleteProfessionalWeeklySlot).not.toHaveBeenCalled();
  fireEvent.click(within(list).getByRole('button', { name: 'Borrar' }));
  fireEvent.click(screen.getByRole('button', { name: 'Borrar horario' }));
  await screen.findByText('Horario habitual borrado.');
  expect(deleteProfessionalWeeklySlot).toHaveBeenCalledWith('professional-1', 'slot-1');
  expect(screen.queryByRole('list', { name: 'Horario habitual' })).toBeNull();
});

it('el colaborador solo ve y configura sus horarios sin opciones de agenda central', async () => {
  useAuth.mockReturnValue({ isAuthenticated: true, role: 'COLLABORATOR', endSession: vi.fn() });
  profiles = [profile('professional-self', 'Pablo', [
    offering('offering-self', 'service-2', 'Depilación'),
  ])];
  page();
  expect(await screen.findByRole('heading', { level: 1, name: 'Mis horarios' })).toBeTruthy();
  expect(await screen.findByRole('heading', { name: 'Tu horario habitual' })).toBeTruthy();
  expect(screen.getByRole('tab', { name: /Mi horario/ })).toHaveAttribute('aria-selected', 'true');
  expect(screen.queryByRole('heading', { level: 2, name: 'Pablo' })).toBeNull();
  fireEvent.click(screen.getByRole('tab', { name: /Mis servicios/ }));
  const card = await screen.findByRole('article', { name: 'Servicio Depilación' });
  expect(screen.queryByRole('button', { name: 'Asignar servicio' })).toBeNull();
  expect(screen.queryByRole('link', { name: 'Configurar agenda del centro' })).toBeNull();
  expect(listEligibleStaff).not.toHaveBeenCalled();
  expect(listServices).not.toHaveBeenCalled();
  fireEvent.change(within(card).getByLabelText('Tipo de franja'), { target: { value: 'dated' } });
  fireEvent.change(within(card).getByLabelText('Fecha'), { target: { value: '2035-06-25' } });
  fireEvent.change(within(card).getByLabelText('Hora de inicio'), { target: { value: '10:00' } });
  fireEvent.change(within(card).getByLabelText('Hora de fin'), { target: { value: '13:00' } });
  fireEvent.click(within(card).getByRole('button', { name: 'Guardar horario' }));
  await screen.findByText('Horario agregado al servicio.');
  expect(addServiceDatedWindow).toHaveBeenCalledWith('professional-self', 'offering-self', {
    startsAt: '2035-06-25T10:00', endsAt: '2035-06-25T13:00',
  });
});

it('crea la ficha en un modal y asigna con el horario de siempre si la profesional lo tiene', async () => {
  eligible = [{ userId: 'user-9', email: 'sofia@correo.uy', role: 'COLLABORATOR' }];
  profiles[0].weeklySlots = [{ id: 'slot-9', weekday: 1, startTime: '09:00:00', endTime: '13:00:00',
    effectiveFrom: '2035-01-01', effectiveUntil: null, enabled: true }];
  page();
  await screen.findByRole('heading', { level: 2, name: 'Leniza' });
  expect(screen.getByText(/en su horario de siempre/)).toBeTruthy();
  fireEvent.change(screen.getByLabelText('Servicio publicado'), { target: { value: 'service-1' } });
  fireEvent.click(screen.getByRole('button', { name: 'Asignar servicio' }));
  await screen.findByText(/Servicio asignado/);
  expect(assignProfessionalService).toHaveBeenCalledWith('professional-1', 'service-1', 'GENERAL');

  fireEvent.click(screen.getByRole('button', { name: 'Nueva ficha' }));
  const dialog = screen.getByRole('dialog', { name: 'Nueva ficha profesional' });
  fireEvent.change(within(dialog).getByLabelText('Cuenta'), { target: { value: 'user-9' } });
  fireEvent.change(within(dialog).getByLabelText('Nombre visible del profesional'), { target: { value: 'Sofía' } });
  fireEvent.click(within(dialog).getByRole('button', { name: 'Crear ficha' }));
  await screen.findByRole('heading', { level: 2, name: 'Sofía' });
  expect(screen.queryByRole('dialog', { name: 'Nueva ficha profesional' })).toBeNull();
  // Sin horario habitual, se asigna con el del centro.
  expect(screen.getByText(/Se reserva «cuando abre el centro»/)).toBeTruthy();
});

it('muestra el error de una franja dentro del modal, sin cerrarlo', async () => {
  addProfessionalWeeklySlot.mockRejectedValue(new Error('La franja se superpone con otra'));
  page();
  fireEvent.click(await screen.findByRole('tab', { name: /Horario habitual/ }));
  fireEvent.click(screen.getByRole('button', { name: 'Agregar franja' }));
  const dialog = screen.getByRole('dialog', { name: 'Agregar franja habitual' });
  fireEvent.change(within(dialog).getByLabelText('Hora de inicio'), { target: { value: '09:00' } });
  fireEvent.change(within(dialog).getByLabelText('Hora de fin'), { target: { value: '12:00' } });
  fireEvent.click(within(dialog).getByRole('button', { name: 'Agregar horario habitual' }));
  expect(await within(dialog).findByRole('alert')).toHaveTextContent('La franja se superpone con otra');
  expect(screen.getAllByRole('alert')).toHaveLength(1);
});

it('resume el horario del centro juntando los días seguidos con el mismo horario', () => {
  const slot = (weekday, startTime, endTime) => ({ weekday, startTime: startTime + ':00', endTime: endTime + ':00' });
  expect(centerSummary([1, 2, 3, 4, 5].map((day) => slot(day, '09:00', '19:00')).concat(slot(6, '09:00', '13:00'))))
    .toBe('Lunes a viernes 09:00–19:00; sábado 09:00–13:00');
  expect(centerSummary([slot(1, '14:00', '18:00'), slot(1, '09:00', '12:00'), slot(2, '09:00', '12:00'),
    slot(2, '14:00', '18:00'), slot(4, '10:00', '16:00')]))
    .toBe('Lunes y martes 09:00–12:00 y 14:00–18:00; jueves 10:00–16:00');
});
