import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import AdminProfessionalsPage from './AdminProfessionalsPage.jsx';
import { useAuth } from '../auth/AuthContext.jsx';
import { listServices } from '../api/servicesApi.js';
import {
  addProfessionalWeeklySlot,
  assignProfessionalService,
  createProfessional,
  listEligibleStaff,
  listProfessionals,
} from '../api/professionalsApi.js';

vi.mock('../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('../api/servicesApi.js', () => ({ listServices: vi.fn() }));
vi.mock('../api/professionalsApi.js', () => ({
  addProfessionalWeeklySlot: vi.fn(), assignProfessionalService: vi.fn(),
  createProfessional: vi.fn(), listEligibleStaff: vi.fn(), listProfessionals: vi.fn(),
}));

let profiles;
let eligible;

beforeEach(() => {
  vi.resetAllMocks();
  profiles = [];
  eligible = [{ userId: 'admin-1', email: 'admin@example.test', role: 'ADMIN' }];
  useAuth.mockReturnValue({ isAuthenticated: true, role: 'ADMIN', endSession: vi.fn() });
  listProfessionals.mockImplementation(async () => structuredClone(profiles));
  listEligibleStaff.mockImplementation(async () => structuredClone(eligible));
  listServices.mockResolvedValue([
    { id: 'service-1', name: 'Facial', durationMinutes: 60, status: 'PUBLISHED' },
  ]);
  createProfessional.mockImplementation(async (data) => {
    eligible = [];
    const profile = { id: 'professional-1', userId: data.userId, name: data.name,
      services: [], weeklySlots: [] };
    profiles = [profile];
    return profile;
  });
  assignProfessionalService.mockImplementation(async (_, serviceId) => {
    profiles[0].services.push({ id: 'offering-1', serviceId, serviceName: 'Facial', enabled: true });
  });
  addProfessionalWeeklySlot.mockImplementation(async (_, data) => {
    profiles[0].weeklySlots.push({ id: 'slot-1', ...data });
  });
});
afterEach(cleanup);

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

it('conecta cuenta, servicio publicado y horario semanal desde administración', async () => {
  page();
  await screen.findByRole('option', { name: 'admin@example.test (Admin)' });
  fireEvent.change(screen.getByLabelText('Cuenta'), { target: { value: 'admin-1' } });
  fireEvent.change(screen.getByLabelText('Nombre visible del profesional'),
    { target: { value: 'Leniza' } });
  fireEvent.click(screen.getByRole('button', { name: 'Crear ficha' }));
  await screen.findByText('Ficha profesional creada. Ahora asigná un servicio y un horario.');
  expect(createProfessional).toHaveBeenCalledWith({ userId: 'admin-1', name: 'Leniza' });

  fireEvent.change(screen.getByLabelText('Servicio publicado'),
    { target: { value: 'service-1' } });
  fireEvent.click(screen.getByRole('button', { name: 'Asignar servicio' }));
  await screen.findByText('Servicio asignado al profesional.');
  expect(assignProfessionalService).toHaveBeenCalledWith('professional-1', 'service-1');

  fireEvent.change(screen.getByLabelText('Desde'), { target: { value: '09:00' } });
  fireEvent.change(screen.getByLabelText('Hasta'), { target: { value: '17:00' } });
  fireEvent.change(screen.getByLabelText('Vigente desde'),
    { target: { value: '2035-01-01' } });
  fireEvent.click(screen.getByRole('button', { name: 'Agregar horario' }));
  await screen.findByText('Horario habitual agregado.');
  expect(addProfessionalWeeklySlot).toHaveBeenCalledWith('professional-1', {
    weekday: 1, startTime: '09:00', endTime: '17:00',
    effectiveFrom: '2035-01-01', effectiveUntil: null,
  });
});
