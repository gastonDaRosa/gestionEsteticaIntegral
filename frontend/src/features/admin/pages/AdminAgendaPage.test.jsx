import { beforeEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Link, MemoryRouter, Routes, Route } from 'react-router-dom';
import AdminAgendaPage from './AdminAgendaPage.jsx';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { getAgenda, saveAgenda } from '../../../api/agendaApi.js';
import { listServices } from '../../../api/servicesApi.js';

vi.mock('../../../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('../../../api/agendaApi.js', () => ({ getAgenda: vi.fn(), saveAgenda: vi.fn() }));
vi.mock('../../../api/servicesApi.js', () => ({ listServices: vi.fn() }));
const empty = { version: -1, definition: { weeklySlots: [], restrictions: [], minimumAdvanceDays: 1 } };
const endSession = vi.fn();
beforeEach(() => {
  vi.resetAllMocks();
  useAuth.mockReturnValue({ isAuthenticated: true, role: 'ADMIN', endSession });
  getAgenda.mockResolvedValue(structuredClone(empty));
  listServices.mockResolvedValue([{ id: 'facial', name: 'Facial', status: 'PUBLISHED' },
    { id: 'draft', name: 'Borrador', status: 'DRAFT' }]);
});
function page() {
  return render(<MemoryRouter initialEntries={['/admin/agenda']}><Routes>
    <Route path="/admin/agenda" element={<><Link to="/admin">Ir a Hoy</Link><AdminAgendaPage /></>} />
    <Route path="/admin" element={<h1>Hoy</h1>} />
    <Route path="/ingresar" element={<h1>Ingresar</h1>} />
  </Routes></MemoryRouter>);
}
async function loaded() { await screen.findByText('No hay restricciones configuradas.'); }
// Abre la hoja del lunes y lo marca abierto (09:00 a 18:00 por defecto).
function openMonday({ apply = true } = {}) {
  fireEvent.click(screen.getByRole('button', { name: /^Editar Lunes/ }));
  fireEvent.click(screen.getByRole('switch', { name: 'Lunes abierto' }));
  if (apply) fireEvent.click(screen.getByRole('button', { name: 'Listo' }));
}
it('removes an existing restriction only after saving and can undo removal', async () => {
  const restriction = { id: 'block-1', type: 'BLOCK', startDate: '2035-06-08', endDate: '2035-06-10', startTime: null, endTime: null, serviceIds: [] };
  const snapshot = { version: 3, definition: { ...empty.definition, restrictions: [restriction] } };
  getAgenda.mockResolvedValue(structuredClone(snapshot));
  saveAgenda.mockImplementation(async value => ({ ...value, version: 4 }));
  page();
  fireEvent.click(await screen.findByRole('button', { name: 'Quitar restricción' }));
  expect(screen.queryByText('Agenda bloqueada')).toBeNull();
  expect(saveAgenda).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Cancelar cambios' }));
  expect(screen.getByText('Agenda bloqueada')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Modificar restricción' }));
  fireEvent.click(screen.getByRole('button', { name: 'Quitar restricción' }));
  expect(screen.queryByRole('form', { name: 'Configurar restricción' })).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Revisar y guardar' }));
  expect(saveAgenda).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar y guardar' }));
  await screen.findByText('Configuración guardada correctamente.');
  expect(saveAgenda).toHaveBeenCalledWith({ version: 3, definition: { ...empty.definition, restrictions: [] } });
});
it('protects the route without querying the API for visitors and customers', () => {
  useAuth.mockReturnValue({ isAuthenticated: false });
  const view = page();
  expect(screen.getByRole('heading', { name: 'Ingresar' })).toBeTruthy();
  view.unmount();
  useAuth.mockReturnValue({ isAuthenticated: true, role: 'CUSTOMER' });
  page();
  expect(screen.getByRole('heading', { name: 'Acceso restringido' })).toBeTruthy();
  expect(getAgenda).not.toHaveBeenCalled();
});
it('loads closed days and saves weekly hours only after confirmation', async () => {
  saveAgenda.mockImplementation(async (value) => ({ ...value, version: 0 }));
  page(); await loaded();
  expect(screen.getAllByText('Cerrado')).toHaveLength(7);
  openMonday({ apply: false });
  fireEvent.change(screen.getByLabelText('Fin Lunes 1'), { target: { value: '17:00' } });
  fireEvent.click(screen.getByRole('button', { name: 'Listo' }));
  expect(screen.getByText('9:00 a 17:00')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Revisar y guardar' }));
  expect(saveAgenda).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar y guardar' }));
  await screen.findByText('Configuración guardada correctamente.');
  expect(saveAgenda).toHaveBeenCalledWith({ version: -1, definition: {
    weeklySlots: [{ weekday: 1, startTime: '09:00', endTime: '17:00' }], restrictions: [], minimumAdvanceDays: 1,
  } });
});
it('discards unconfirmed changes without calling the API', async () => {
  page(); await loaded();
  openMonday();
  expect(screen.getAllByText('Cerrado')).toHaveLength(6);
  fireEvent.click(screen.getByRole('button', { name: 'Cancelar cambios' }));
  expect(screen.getAllByText('Cerrado')).toHaveLength(7);
  expect(saveAgenda).not.toHaveBeenCalled();
});
it('creates a daily service restriction and offers only published services', async () => {
  page(); await loaded();
  fireEvent.click(screen.getByRole('button', { name: 'Nueva restricción' }));
  fireEvent.change(screen.getByLabelText('Desde el día'), { target: { value: '2035-06-08' } });
  fireEvent.change(screen.getByLabelText('Hasta el día (inclusive)'), { target: { value: '2035-06-10' } });
  fireEvent.click(screen.getByLabelText('Día completo'));
  fireEvent.change(screen.getByLabelText('Tipo de restricción'), { target: { value: 'ALLOW_SERVICES' } });
  expect(screen.queryByLabelText('Borrador')).toBeNull();
  fireEvent.click(screen.getByLabelText('Facial'));
  fireEvent.click(screen.getByRole('button', { name: 'Agregar a los cambios' }));
  expect(screen.getByText('Solo servicios seleccionados')).toBeTruthy();
  expect(screen.getByText(/09:00 a 18:00 cada día/)).toBeTruthy();
  expect(saveAgenda).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Modificar restricción' }));
  fireEvent.change(screen.getByLabelText('Hora de fin'), { target: { value: '16:00' } });
  fireEvent.click(screen.getByRole('button', { name: 'Cancelar restricción' }));
  expect(screen.getByText(/09:00 a 18:00 cada día/)).toBeTruthy();
});
it('rejects invalid hours inside the day sheet', async () => {
  page(); await loaded();
  openMonday({ apply: false });
  fireEvent.change(screen.getByLabelText('Fin Lunes 1'), { target: { value: '08:00' } });
  fireEvent.click(screen.getByRole('button', { name: 'Listo' }));
  expect(screen.getByRole('alert').textContent).toContain('anterior al fin');
  expect(screen.getByRole('dialog', { name: 'Lunes' })).toBeTruthy();
  expect(saveAgenda).not.toHaveBeenCalled();
});

it('copies a day to other days and discards the sheet when closed', async () => {
  page(); await loaded();
  openMonday({ apply: false });
  fireEvent.click(screen.getByRole('button', { name: '+ Agregar otra franja' }));
  fireEvent.change(screen.getByLabelText('Fin Lunes 1'), { target: { value: '13:00' } });
  fireEvent.change(screen.getByLabelText('Inicio Lunes 2'), { target: { value: '14:00' } });
  fireEvent.change(screen.getByLabelText('Fin Lunes 2'), { target: { value: '19:00' } });
  fireEvent.click(screen.getByRole('checkbox', { name: 'Martes' }));
  fireEvent.click(screen.getByRole('button', { name: 'Listo' }));
  expect(screen.getAllByText('9:00 a 13:00 · 14:00 a 19:00')).toHaveLength(2);
  expect(screen.getByText(/copiado a martes/)).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: /^Editar Martes/ }));
  fireEvent.click(screen.getByRole('switch', { name: 'Martes abierto' }));
  fireEvent.click(screen.getByRole('button', { name: 'Cerrar' }));
  expect(screen.getAllByText('9:00 a 13:00 · 14:00 a 19:00')).toHaveLength(2);
});
it('keeps edits when the backend reports booking conflicts', async () => {
  saveAgenda.mockRejectedValue({ status: 409, code: 'EXISTING_BOOKINGS', message: 'La configuración afecta reservas vigentes' });
  page(); await loaded();
  openMonday();
  fireEvent.click(screen.getByRole('button', { name: 'Revisar y guardar' }));
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar y guardar' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('reservas vigentes');
  expect(screen.getByText('9:00 a 18:00')).toBeTruthy();
});
it('requires reloading after a stale edit and disables further saves', async () => {
  saveAgenda.mockRejectedValue({ status: 409, code: 'AGENDA_CHANGED', message: 'La agenda cambió' });
  page(); await loaded();
  fireEvent.click(screen.getByRole('button', { name: 'Revisar y guardar' }));
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar y guardar' }));
  await screen.findByRole('alert');
  expect(screen.getByRole('button', { name: 'Revisar y guardar' })).toBeDisabled();
  fireEvent.click(screen.getByRole('button', { name: 'Recargar agenda' }));
  await waitFor(() => expect(getAgenda).toHaveBeenCalledTimes(2));
});
it('retries a loading error and shows the save error (session expiry is handled by httpClient)', async () => {
  getAgenda.mockRejectedValueOnce({ message: 'Sin conexión' });
  page();
  await screen.findByText('Sin conexión');
  fireEvent.click(screen.getByRole('button', { name: 'Recargar agenda' }));
  await loaded();
  saveAgenda.mockRejectedValue({ status: 401, message: 'Sesión vencida' });
  fireEvent.click(screen.getByRole('button', { name: 'Revisar y guardar' }));
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar y guardar' }));
  expect(await screen.findByText('Sesión vencida')).toBeTruthy();
});

it('changes the minimum advance with the stepper without going below one day', async () => {
  saveAgenda.mockImplementation(async (value) => ({ ...value, version: 0 }));
  page(); await loaded();
  expect(screen.getByRole('button', { name: 'Restar un día' })).toBeDisabled();
  fireEvent.click(screen.getByRole('button', { name: 'Sumar un día' }));
  fireEvent.click(screen.getByRole('button', { name: 'Sumar un día' }));
  expect(screen.getByLabelText('Reservar con anticipación')).toHaveValue(3);
  expect(screen.getByText('Tenés cambios sin guardar')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Revisar y guardar' }));
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar y guardar' }));
  await screen.findByText('Configuración guardada correctamente.');
  expect(saveAgenda).toHaveBeenCalledWith(expect.objectContaining({
    definition: expect.objectContaining({ minimumAdvanceDays: 3 }),
  }));
});
it('adds a Jornada Especial and saves it with the agenda', async () => {
  listServices.mockResolvedValue([{ id: 'laser', name: 'Depilación láser', status: 'PUBLISHED', specialDay: true }]);
  saveAgenda.mockImplementation(async (value) => ({ ...value, version: 0 }));
  page();
  await screen.findByText('No hay jornadas especiales configuradas.');
  expect(screen.getByText('Servicios de jornada: Depilación láser.')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Nueva jornada' }));
  const form = screen.getByRole('form', { name: 'Configurar jornada especial' });
  fireEvent.change(form.querySelector('input[type="date"]'), { target: { value: '2035-06-10' } });
  const [start, end] = form.querySelectorAll('input[type="time"]');
  fireEvent.change(start, { target: { value: '18:00' } });
  fireEvent.change(end, { target: { value: '14:00' } });
  fireEvent.click(screen.getByRole('button', { name: 'Agregar a los cambios' }));
  expect(screen.getByRole('alert').textContent).toBe('La hora de inicio debe ser anterior a la de fin.');
  fireEvent.change(start, { target: { value: '14:00' } });
  fireEvent.change(end, { target: { value: '18:00' } });
  fireEvent.click(screen.getByRole('button', { name: 'Agregar a los cambios' }));
  expect(screen.getByText('dom 10 jun 2035 · 14:00 a 18:00')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Revisar y guardar' }));
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar y guardar' }));
  await screen.findByText('Configuración guardada correctamente.');
  expect(saveAgenda).toHaveBeenCalledWith({ version: -1, definition: { ...empty.definition,
    specialDays: [expect.objectContaining({ date: '2035-06-10', startTime: '14:00', endTime: '18:00' })] } });
});
it('warns when no service is marked for Jornada Especial', async () => {
  page();
  expect(await screen.findByText('Ningún servicio está marcado como de Jornada Especial. Marcalo desde Servicios.')).toBeTruthy();
});
it('shows restriction dates in a readable way', async () => {
  const restriction = { id: 'block-1', type: 'BLOCK', startDate: '2035-12-24', endDate: '2035-12-26', startTime: null, endTime: null, serviceIds: [] };
  getAgenda.mockResolvedValue(structuredClone({ version: 3, definition: { ...empty.definition, restrictions: [restriction] } }));
  page();
  expect(await screen.findByText(/24 al 26 dic 2035 · Días completos/)).toBeTruthy();
});
it('leaves freely when nothing changed', async () => {
  page();
  await loaded();
  fireEvent.click(screen.getByRole('link', { name: 'Ir a Hoy' }));
  expect(await screen.findByRole('heading', { name: 'Hoy' })).toBeTruthy();
});
it('asks before leaving with unsaved changes and can stay or leave', async () => {
  page();
  await loaded();
  openMonday();
  fireEvent.click(screen.getByRole('link', { name: 'Ir a Hoy' }));
  const dialog = await screen.findByRole('dialog', { name: '¿Salir sin guardar?' });
  fireEvent.click(within(dialog).getByRole('button', { name: 'Seguir editando' }));
  expect(screen.queryByRole('heading', { name: 'Hoy' })).toBeNull();
  expect(screen.getByText('Tenés cambios sin guardar')).toBeTruthy();
  fireEvent.click(screen.getByRole('link', { name: 'Ir a Hoy' }));
  fireEvent.click(within(await screen.findByRole('dialog', { name: '¿Salir sin guardar?' }))
    .getByRole('button', { name: 'Salir sin guardar' }));
  expect(await screen.findByRole('heading', { name: 'Hoy' })).toBeTruthy();
});
