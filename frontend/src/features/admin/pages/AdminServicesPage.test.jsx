import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import AdminServicesPage from './AdminServicesPage.jsx';
import { useAuth } from '../../../auth/AuthContext.jsx';
import {
  createService,
  listServices,
  updateService,
  publishService,
  deactivateService,
} from '../../../api/servicesApi.js';

import { assignProfessionalService, listProfessionals } from '../../../api/professionalsApi.js';

vi.mock('../../../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('../../../api/professionalsApi.js', () => ({
  listProfessionals: vi.fn(),
  assignProfessionalService: vi.fn(),
}));
vi.mock('../../../api/servicesApi.js', () => ({
  listServices: vi.fn(),
  createService: vi.fn(),
  updateService: vi.fn(),
  publishService: vi.fn(),
  deactivateService: vi.fn(),
}));

const service = {
  id: 'service-1',
  name: 'Facial',
  durationMinutes: 60,
  currentPrice: 1000,
  currentDeposit: 200,
  status: 'DRAFT',
};

afterEach(() => {
  cleanup();
  vi.resetAllMocks();
});

beforeEach(() => {
  listProfessionals.mockResolvedValue([]);
});

const ana = {
  id: 'professional-1', name: 'Ana', services: [],
  weeklySlots: [{ id: 'slot-1', weekday: 1, startTime: '09:00', endTime: '13:00', enabled: true }],
};
const sofia = { id: 'professional-2', name: 'Sofía', services: [], weeklySlots: [] };

function renderPage(session = { isAuthenticated: true, role: 'ADMIN' }) {
  useAuth.mockReturnValue(session);
  return render(
    <MemoryRouter initialEntries={['/admin/servicios']}>
      <Routes>
        <Route path="/admin/servicios" element={<AdminServicesPage />} />
        <Route path="/ingresar" element={<h1>Ingresar</h1>} />
      </Routes>
    </MemoryRouter>
  );
}

it('no consulta la API para visitantes ni usuarios sin rol administrador', () => {
  const view = renderPage({ isAuthenticated: false, role: null });
  expect(screen.getByRole('heading', { name: 'Ingresar' })).toBeTruthy();
  view.unmount();
  renderPage({ isAuthenticated: true, role: 'COLLABORATOR' });
  expect(screen.getByRole('heading', { name: 'Acceso restringido' })).toBeTruthy();
  expect(listServices).not.toHaveBeenCalled();
});

it('muestra carga y listado vacío antes de crear un servicio', async () => {
  listServices.mockResolvedValue([]);
  createService.mockResolvedValue(service);
  renderPage();
  expect(screen.getByText('Cargando servicios…')).toBeTruthy();
  expect(await screen.findByText(/Todavía no hay servicios/)).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Nuevo servicio' }));
  fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Facial' } });
  fireEvent.change(screen.getByLabelText('Duración (minutos)'), { target: { value: '60' } });
  fireEvent.change(screen.getByLabelText('Precio ($ UYU)'), { target: { value: '1000' } });
  fireEvent.change(screen.getByLabelText('Seña ($ UYU)'), { target: { value: '200' } });
  fireEvent.submit(screen.getByRole('form', { name: 'Nuevo servicio' }));
  expect(await screen.findByText('Servicio creado correctamente.')).toBeTruthy();
  expect(createService).toHaveBeenCalledWith({
    description: '', conditions: '', waitingMinutes: 0, specialDay: false,
    name: 'Facial',
    durationMinutes: 60,
    currentPrice: '1000',
    currentDeposit: '200',
  });
  expect(screen.getByRole('heading', { name: 'Facial' })).toBeTruthy();
});

it('edita un servicio sin duplicarlo y permite cancelar', async () => {
  listServices.mockResolvedValue([service]);
  updateService.mockResolvedValue({ ...service, name: 'Facial completo' });
  renderPage();
  fireEvent.click(await screen.findByRole('button', { name: 'Editar Facial' }));
  expect(screen.queryByRole('button', { name: /Condiciones de pago/ })).toBeNull();
  expect(document.getElementById('service-currentDeposit').value).toBe('200');
  fireEvent.change(document.getElementById('service-currentPrice'), { target: { value: '1200' } });
  fireEvent.change(document.getElementById('service-currentDeposit'), { target: { value: '300' } });
  fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Facial completo' } });
  fireEvent.submit(screen.getByRole('form', { name: 'Editar servicio' }));
  expect(await screen.findByText('Servicio actualizado correctamente.')).toBeTruthy();
  expect(updateService).toHaveBeenCalledWith(
    'service-1',
    expect.objectContaining({ name: 'Facial completo', currentPrice: '1200', currentDeposit: '300' })
  );
  expect(screen.getAllByRole('listitem')).toHaveLength(1);
  fireEvent.click(screen.getByRole('button', { name: 'Editar Facial completo' }));
  fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
  expect(screen.queryByRole('form')).toBeNull();
});

it('rechaza una seña superior al precio antes de enviarla a la API', async () => {
  listServices.mockResolvedValue([service]);
  renderPage();
  fireEvent.click(await screen.findByRole('button', { name: 'Editar Facial' }));
  fireEvent.change(screen.getByLabelText('Precio ($ UYU)'), { target: { value: '100' } });
  fireEvent.submit(screen.getByRole('form', { name: 'Editar servicio' }));
  expect(await screen.findByText('La seña no puede superar el precio')).toBeTruthy();
  expect(updateService).not.toHaveBeenCalled();
});

it('muestra errores de carga y permite reintentar', async () => {
  listServices.mockRejectedValueOnce(new Error('Sin conexión')).mockResolvedValueOnce([service]);
  renderPage();
  expect(await screen.findByRole('alert')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Reintentar' }));
  expect(await screen.findByRole('heading', { name: 'Facial' })).toBeTruthy();
});

it('permite cancelar antes de publicar sin enviar cambios', async () => {
  listServices.mockResolvedValue([service]);
  renderPage();
  fireEvent.click(await screen.findByRole('button', { name: 'Publicar Facial' }));
  expect(screen.getByRole('dialog', { name: 'Publicar servicio' })).toBeTruthy();
  expect(publishService).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
  expect(screen.queryByRole('dialog')).toBeNull();
  expect(screen.getByText('Borrador')).toBeTruthy();
  expect(publishService).not.toHaveBeenCalled();
});

it('publica, desactiva y permite volver a publicar con confirmación', async () => {
  listServices.mockResolvedValue([service]);
  publishService.mockResolvedValue({ ...service, status: 'PUBLISHED' });
  deactivateService.mockResolvedValue({ ...service, status: 'INACTIVE' });
  renderPage();
  fireEvent.click(await screen.findByRole('button', { name: 'Publicar Facial' }));
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar publicación' }));
  expect(await screen.findByText('Servicio publicado correctamente.')).toBeTruthy();
  expect(screen.getByText('Publicado')).toBeTruthy();
  expect(publishService).toHaveBeenCalledWith('service-1');
  fireEvent.click(screen.getByRole('button', { name: 'Desactivar Facial' }));
  expect(screen.getByText(/Las reservas y operaciones existentes se conservarán/)).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
  expect(deactivateService).not.toHaveBeenCalled();
  fireEvent.click(screen.getByRole('button', { name: 'Desactivar Facial' }));
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar desactivación' }));
  expect(await screen.findByText('Servicio desactivado correctamente.')).toBeTruthy();
  expect(screen.getByText('Inactivo')).toBeTruthy();
  expect(screen.getByRole('button', { name: 'Publicar Facial' })).toBeTruthy();
});

it('mantiene el estado y permite corregir tras un error de publicación', async () => {
  listServices.mockResolvedValue([service]);
  publishService.mockRejectedValue(new Error('Completá los datos del servicio'));
  renderPage();
  fireEvent.click(await screen.findByRole('button', { name: 'Publicar Facial' }));
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar publicación' }));
  expect(await screen.findByRole('alert')).toBeTruthy();
  expect(screen.getByText('Borrador')).toBeTruthy();
  expect(screen.getByRole('button', { name: 'Cancelar' })).toBeTruthy();
});

it('conserva el formulario y muestra las validaciones recibidas de la API', async () => {
  listServices.mockResolvedValue([service]);
  updateService.mockRejectedValue({
    message: 'Hay datos inválidos',
    body: { errors: { name: 'Nombre inválido' } },
  });
  renderPage();
  fireEvent.click(await screen.findByRole('button', { name: 'Editar Facial' }));
  fireEvent.submit(screen.getByRole('form', { name: 'Editar servicio' }));
  expect(await screen.findByText('Nombre inválido')).toBeTruthy();
  expect(screen.getByRole('alert').textContent).toBe('Hay datos inválidos');
  expect(screen.getByLabelText('Nombre').getAttribute('aria-invalid')).toBe('true');
});

it('bloquea envíos repetidos mientras se guarda y muestra permisos revocados', async () => {
  listServices.mockResolvedValue([service]);
  let rejectSave;
  updateService.mockReturnValue(
    new Promise((resolve, reject) => {
      rejectSave = reject;
    })
  );
  renderPage();
  fireEvent.click(await screen.findByRole('button', { name: 'Editar Facial' }));
  fireEvent.submit(screen.getByRole('form', { name: 'Editar servicio' }));
  expect(screen.getByRole('button', { name: 'Guardando…' }).disabled).toBe(true);
  rejectSave({ status: 403 });
  await waitFor(() => expect(screen.getByRole('alert').textContent).toContain('No tenés permisos'));
  expect(screen.queryByRole('form')).toBeNull();
});

it('duplica un servicio como borrador nuevo con sus datos precargados', async () => {
  listServices.mockResolvedValue([service]);
  createService.mockResolvedValue({ ...service, id: 'service-2', name: 'Facial (copia)' });
  renderPage();
  fireEvent.click(await screen.findByRole('button', { name: 'Duplicar Facial' }));
  expect(screen.getByLabelText('Nombre').value).toBe('Facial (copia)');
  expect(screen.getByLabelText('Duración (minutos)').value).toBe('60');
  fireEvent.submit(screen.getByRole('form', { name: 'Nuevo servicio' }));
  expect(await screen.findByText('Servicio creado correctamente.')).toBeTruthy();
  expect(createService).toHaveBeenCalledWith(expect.objectContaining({ name: 'Facial (copia)' }));
  expect(updateService).not.toHaveBeenCalled();
});

it('filtra los servicios por estado', async () => {
  listServices.mockResolvedValue([service, { ...service, id: 'service-2', name: 'Masaje', status: 'PUBLISHED' }]);
  renderPage();
  fireEvent.click(await screen.findByRole('button', { name: /Publicados/ }));
  expect(screen.getByRole('heading', { name: 'Masaje' })).toBeTruthy();
  expect(screen.queryByRole('heading', { name: 'Facial' })).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: /Todos/ }));
  expect(screen.getByRole('heading', { name: 'Facial' })).toBeTruthy();
});

it('marca un servicio nuevo como de Jornada Especial', async () => {
  listServices.mockResolvedValue([]);
  createService.mockResolvedValue({ ...service, specialDay: true });
  renderPage();
  await screen.findByText(/Todavía no hay servicios/);
  fireEvent.click(screen.getByRole('button', { name: 'Nuevo servicio' }));
  fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Depilación' } });
  fireEvent.change(screen.getByLabelText('Duración (minutos)'), { target: { value: '45' } });
  fireEvent.change(screen.getByLabelText('Precio ($ UYU)'), { target: { value: '900' } });
  fireEvent.change(screen.getByLabelText('Seña ($ UYU)'), { target: { value: '0' } });
  fireEvent.click(screen.getByLabelText('Servicio de Jornada Especial'));
  fireEvent.submit(screen.getByRole('form', { name: 'Nuevo servicio' }));
  await screen.findByText('Servicio creado correctamente.');
  expect(createService).toHaveBeenCalledWith(expect.objectContaining({ name: 'Depilación', specialDay: true }));
});

it('calcula la seña con los atajos y avisa en vivo si supera el precio', async () => {
  listServices.mockResolvedValue([]);
  renderPage();
  await screen.findByText(/Todavía no hay servicios/);
  fireEvent.click(screen.getByRole('button', { name: 'Nuevo servicio' }));
  fireEvent.change(screen.getByLabelText('Duración (minutos)'), { target: { value: '60' } });
  fireEvent.change(screen.getByLabelText('Espera posterior (minutos)'), { target: { value: '10' } });
  expect(screen.getByText(/Ocupa/).textContent).toBe('Ocupa 70 min en la agenda.');
  fireEvent.change(screen.getByLabelText('Precio ($ UYU)'), { target: { value: '1000' } });
  fireEvent.click(screen.getByRole('button', { name: '50 %' }));
  expect(screen.getByLabelText('Seña ($ UYU)').value).toBe('500');
  expect(screen.getByRole('button', { name: '50 %' }).getAttribute('aria-pressed')).toBe('true');
  expect(screen.getByText(/Resta/).textContent).toMatch(/Resta\s+\$\s*500,00 en el local/);
  fireEvent.change(screen.getByLabelText('Seña ($ UYU)'), { target: { value: '1500' } });
  expect(screen.getByText('La seña no puede superar el precio')).toBeTruthy();
  expect(screen.getByRole('button', { name: 'Guardar servicio' }).disabled).toBe(true);
});

it('después de crear un servicio ofrece publicarlo y asignarlo a quien lo hace', async () => {
  listServices.mockResolvedValue([]);
  listProfessionals.mockResolvedValue([ana, sofia]);
  createService.mockResolvedValue(service);
  publishService.mockResolvedValue({ ...service, status: 'PUBLISHED' });
  assignProfessionalService.mockResolvedValue({ id: 'offering-1' });
  renderPage();
  await screen.findByText(/Todavía no hay servicios/);
  fireEvent.click(screen.getByRole('button', { name: 'Nuevo servicio' }));
  fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Facial' } });
  fireEvent.change(screen.getByLabelText('Duración (minutos)'), { target: { value: '60' } });
  fireEvent.change(screen.getByLabelText('Precio ($ UYU)'), { target: { value: '1000' } });
  fireEvent.change(screen.getByLabelText('Seña ($ UYU)'), { target: { value: '200' } });
  fireEvent.submit(screen.getByRole('form', { name: 'Nuevo servicio' }));

  const dialog = await screen.findByRole('dialog', { name: '¿Quién lo hace?' });
  expect(within(dialog).getByRole('button', { name: 'Publicar y asignar' }).disabled).toBe(true);
  expect(within(dialog).getByText('En su horario de siempre')).toBeTruthy();
  expect(within(dialog).getByText('Cuando abre el centro')).toBeTruthy();
  fireEvent.click(within(dialog).getByRole('checkbox', { name: /Ana/ }));
  listProfessionals.mockResolvedValue([{ ...ana, services: [{ id: 'offering-1', serviceId: 'service-1', enabled: true }] }, sofia]);
  fireEvent.click(within(dialog).getByRole('button', { name: 'Publicar y asignar' }));

  expect(await screen.findByText('Facial ya se puede reservar con una profesional.')).toBeTruthy();
  expect(publishService).toHaveBeenCalledWith('service-1');
  expect(assignProfessionalService).toHaveBeenCalledWith('professional-1', 'service-1', 'GENERAL');
  expect(screen.queryByRole('dialog', { name: '¿Quién lo hace?' })).toBeNull();
  expect(screen.getByText('Lo hace: Ana')).toBeTruthy();
  expect(screen.getByText('Publicado')).toBeTruthy();
});

it('la tarjeta avisa cuando nadie hace el servicio y no lo muestra a colaboradores', async () => {
  listServices.mockResolvedValue([{ ...service, status: 'PUBLISHED' }]);
  listProfessionals.mockResolvedValue([ana]);
  renderPage();
  expect(await screen.findByText('Nadie lo hace todavía.')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Elegir quién hace Facial' }));
  expect(screen.getByRole('button', { name: 'Asignar' })).toBeTruthy();
  cleanup();
  listProfessionals.mockClear();

  listServices.mockResolvedValue([{ ...service, status: 'PUBLISHED' }]);
  renderPage({ isAuthenticated: true, role: 'COLLABORATOR', permissions: ['MANAGE_SERVICES'] });
  await screen.findByRole('heading', { name: 'Facial' });
  expect(listProfessionals).not.toHaveBeenCalled();
  expect(screen.queryByText('Nadie lo hace todavía.')).toBeNull();
});

it('da formato a la descripción con la barra y muestra la vista previa', async () => {
  listServices.mockResolvedValue([{ ...service, description: 'Limpieza profunda' }]);
  updateService.mockResolvedValue(service);
  renderPage();
  fireEvent.click(await screen.findByRole('button', { name: 'Editar Facial' }));
  const field = screen.getByLabelText('Descripción');
  field.setSelectionRange(0, 8);
  const toolbar = screen.getByRole('group', { name: 'Formato de la descripción' });
  fireEvent.click(within(toolbar).getByRole('button', { name: 'Negrita' }));
  expect(field.value).toBe('**Limpieza** profunda');
  fireEvent.keyDown(field, { key: 'i', ctrlKey: true });
  expect(field.value).toBe('***Limpieza*** profunda');
  fireEvent.click(within(toolbar).getByRole('button', { name: 'Lista con viñetas' }));
  expect(field.value).toBe('- ***Limpieza*** profunda');

  fireEvent.click(screen.getByRole('button', { name: 'Vista previa' }));
  const preview = screen.getByRole('region', { name: 'Vista previa' });
  expect(within(preview).getByRole('listitem').querySelector('strong em').textContent).toBe('Limpieza');
  expect(within(toolbar).getByRole('button', { name: 'Negrita' }).disabled).toBe(true);

  fireEvent.submit(screen.getByRole('form', { name: 'Editar servicio' }));
  await waitFor(() => expect(updateService).toHaveBeenCalledWith('service-1',
    expect.objectContaining({ description: '- ***Limpieza*** profunda' })));
});
