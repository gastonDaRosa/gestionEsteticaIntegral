import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen } from '@testing-library/react';
import PaymentConditionsDialog from './PaymentConditionsDialog.jsx';
import { getPaymentConditions, getPaymentConditionsHistory, savePaymentConditions } from '../../../api/paymentConditionsApi.js';

vi.mock('../../../api/paymentConditionsApi.js', () => ({
  getPaymentConditions: vi.fn(), getPaymentConditionsHistory: vi.fn(), savePaymentConditions: vi.fn(),
}));
const service = { id: 'service-1', name: 'Facial' };
const current = {
  serviceId: service.id, serviceName: service.name, price: 1000, paymentMode: 'DEPOSIT',
  depositType: 'FIXED_AMOUNT', depositValue: 200, requiredAmount: 200, transferEnabled: true, cashEnabled: false,
  mercadoPagoEnabled: false, mercadoPagoAvailable: true,
  transferAvailable: true, paymentHoldHours: 12, approvalHoldHours: 24, version: 3,
};
beforeEach(() => {
  getPaymentConditions.mockResolvedValue(current);
  getPaymentConditionsHistory.mockResolvedValue([]);
});
afterEach(() => vi.resetAllMocks());

it('requiere revisar y confirmar, y envía la versión y el porcentaje elegido', async () => {
  const saved = vi.fn();
  savePaymentConditions.mockResolvedValue({ ...current, depositType: 'PERCENTAGE', depositValue: 25 });
  render(<PaymentConditionsDialog service={service} onClose={vi.fn()} onSaved={saved} />);
  fireEvent.change(await screen.findByLabelText('Tipo de seña'), { target: { value: 'PERCENTAGE' } });
  fireEvent.change(screen.getByLabelText('Porcentaje de seña'), { target: { value: '25' } });
  fireEvent.click(screen.getByRole('button', { name: 'Revisar configuración' }));
  expect(savePaymentConditions).not.toHaveBeenCalled();
  expect(screen.getByLabelText('Resumen de condiciones')).toHaveTextContent('250,00');
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar condiciones' }));
  await screen.findByRole('button', { name: 'Confirmar condiciones' });
  expect(savePaymentConditions).toHaveBeenCalledWith(service.id, {
    paymentMode: 'DEPOSIT', depositType: 'PERCENTAGE', depositValue: '25',
    version: 3,
  });
});
it('permite volver a editar antes de confirmar sin guardar', async () => {
  render(<PaymentConditionsDialog service={service} onClose={vi.fn()} onSaved={vi.fn()} />);
  await screen.findByLabelText('Modalidad');
  fireEvent.click(screen.getByRole('button', { name: 'Revisar configuración' }));
  fireEvent.click(screen.getByRole('button', { name: 'Volver a editar' }));
  expect(screen.getByLabelText('Importe de seña ($ UYU)')).toHaveValue(200);
  expect(savePaymentConditions).not.toHaveBeenCalled();
});
it('cancelar sin editar cierra sin modificar la configuración', async () => {
  const close = vi.fn();
  render(<PaymentConditionsDialog service={service} onClose={close} onSaved={vi.fn()} />);
  await screen.findByLabelText('Modalidad');
  fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
  expect(close).toHaveBeenCalled();
  expect(savePaymentConditions).not.toHaveBeenCalled();
});
it('configura solo la seña y remite los medios a la configuración global', async () => {
  render(<PaymentConditionsDialog service={service} onClose={vi.fn()} onSaved={vi.fn()} />);
  await screen.findByLabelText('Modalidad');
  expect(screen.queryByRole('checkbox')).toBeNull();
  expect(screen.getByText(/Los medios de pago, las cuentas y los plazos/)).toBeTruthy();
  fireEvent.change(screen.getByLabelText('Importe de seña ($ UYU)'), { target: { value: '0' } });
  fireEvent.click(screen.getByRole('button', { name: 'Revisar configuración' }));
  expect(screen.getByLabelText('Resumen de condiciones')).toHaveTextContent('0,00');
});
it('ante conflicto exige recargar y utiliza la nueva versión', async () => {
  savePaymentConditions.mockRejectedValueOnce({ status: 409 });
  render(<PaymentConditionsDialog service={service} onClose={vi.fn()} onSaved={vi.fn()} />);
  await screen.findByLabelText('Modalidad');
  fireEvent.click(screen.getByRole('button', { name: 'Revisar configuración' }));
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar condiciones' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Otra persona modificó');
  expect(screen.queryByRole('button', { name: 'Confirmar condiciones' })).toBeNull();
  getPaymentConditions.mockResolvedValue({ ...current, version: 4, depositValue: 300 });
  fireEvent.click(screen.getByRole('button', { name: 'Recargar condiciones' }));
  expect(await screen.findByLabelText('Importe de seña ($ UYU)')).toHaveValue(300);
});
it('permite reintentar un fallo de guardado conservando el resumen', async () => {
  savePaymentConditions.mockRejectedValueOnce(new Error('No se pudo guardar'));
  render(<PaymentConditionsDialog service={service} onClose={vi.fn()} onSaved={vi.fn()} />);
  await screen.findByLabelText('Modalidad');
  fireEvent.click(screen.getByRole('button', { name: 'Revisar configuración' }));
  fireEvent.click(screen.getByRole('button', { name: 'Confirmar condiciones' }));
  expect(await screen.findByRole('alert')).toHaveTextContent('No se pudo guardar');
  expect(screen.getByRole('button', { name: 'Confirmar condiciones' })).toBeEnabled();
});

it('un servicio desactivado mientras se abría el diálogo no permite guardar', async () => {
  getPaymentConditions.mockResolvedValue({ ...current, serviceStatus: 'INACTIVE' });
  render(<PaymentConditionsDialog service={service} onClose={vi.fn()} onSaved={vi.fn()} />);
  expect(await screen.findByRole('alert')).toHaveTextContent('El servicio está inactivo');
  expect(screen.queryByRole('button', { name: 'Revisar configuración' })).toBeNull();
});
