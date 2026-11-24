import { afterEach, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import AdminTransferProofsPage from './AdminTransferProofsPage.jsx';
import { useAuth } from '../../../auth/AuthContext.jsx';
import {
  approveLateTransfer, fetchTransferProof, getTransferProofHistory, proofFileName,
} from '../../../api/bookingsApi.js';

vi.mock('../../../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('../../../api/bookingsApi.js', () => ({
  getTransferProofHistory: vi.fn(), fetchTransferProof: vi.fn(), proofFileName: vi.fn(),
  approveLateTransfer: vi.fn(),
}));

afterEach(() => vi.resetAllMocks());

const expired = {
  proofId: 'proof-expired', reviewStatus: 'PENDING', submittedAt: '2035-06-01T09:00:00', reviewedAt: null,
  amount: 200, bookingId: '77777777-7777-4777-8777-777777777777', bookingStatus: 'EXPIRED',
  clientName: 'Cliente Vencida', serviceName: 'Depilación', professionalName: 'Leniza',
  startsAt: '2035-06-08T10:00:00', endsAt: '2035-06-08T11:00:00', heldUntil: '2035-06-02T09:00:00',
};
const accepted = { ...expired, proofId: 'proof-accepted', reviewStatus: 'ACCEPTED', reviewedAt: '2035-06-01T12:00:00',
  bookingId: '88888888-8888-4888-8888-888888888888', bookingStatus: 'CONFIRMED', clientName: 'Cliente Confirmada' };

const pageOf = (items, { page = 0, totalPages = 1, totalItems = items.length } = {}) =>
  ({ items, page, size: 20, totalItems, totalPages });

function renderPage(role = 'ADMIN') {
  useAuth.mockReturnValue({ isAuthenticated: true, role });
  return render(<MemoryRouter><AdminTransferProofsPage /></MemoryRouter>);
}

it('solo ADMIN accede al historial de comprobantes', () => {
  renderPage('COLLABORATOR');
  expect(screen.getByRole('heading', { name: 'Acceso restringido' })).toBeTruthy();
  expect(getTransferProofHistory).not.toHaveBeenCalled();
});

it('muestra cada comprobante con el estado del comprobante y el de la reserva por separado', async () => {
  getTransferProofHistory.mockResolvedValue(pageOf([expired, accepted]));
  renderPage();
  const list = await screen.findByLabelText('Comprobantes');
  const rows = within(list).getAllByRole('article');
  expect(rows).toHaveLength(2);
  expect(rows[0]).toHaveTextContent('Cliente Vencida · Depilación');
  expect(rows[0]).toHaveTextContent('ComprobanteEn revisión');
  expect(rows[0]).toHaveTextContent('ReservaSolicitud vencida');
  expect(rows[1]).toHaveTextContent('ComprobanteAceptado');
  expect(rows[1]).toHaveTextContent('ReservaTurno confirmado');
  expect(rows[0]).toHaveTextContent('77777777'.toUpperCase());
  expect(getTransferProofHistory).toHaveBeenCalledWith(
    { reviewStatus: '', bookingStatus: '', page: 0, size: 20 }, expect.any(AbortSignal));
  expect(screen.queryByRole('navigation', { name: 'Páginas de comprobantes' })).toBeNull();
});

it('pagina en el servidor y vuelve a la primera página al cambiar un filtro', async () => {
  getTransferProofHistory.mockImplementation(async ({ page }) =>
    pageOf([{ ...expired, proofId: 'proof-' + page, clientName: 'Cliente página ' + (page + 1) }],
      { page, totalPages: 3, totalItems: 45 }));
  renderPage();
  expect(await screen.findByText(/Cliente página 1/)).toBeTruthy();
  const pages = screen.getByRole('navigation', { name: 'Páginas de comprobantes' });
  expect(pages).toHaveTextContent('Página 1 de 3 · 45 comprobantes');
  expect(within(pages).getByRole('button', { name: 'Anterior' })).toBeDisabled();

  fireEvent.click(within(pages).getByRole('button', { name: 'Siguiente' }));
  expect(await screen.findByText(/Cliente página 2/)).toBeTruthy();
  expect(getTransferProofHistory).toHaveBeenLastCalledWith(
    { reviewStatus: '', bookingStatus: '', page: 1, size: 20 }, expect.any(AbortSignal));

  fireEvent.change(screen.getByRole('combobox', { name: 'Estado de la reserva' }), { target: { value: 'EXPIRED' } });
  await waitFor(() => expect(getTransferProofHistory).toHaveBeenLastCalledWith(
    { reviewStatus: '', bookingStatus: 'EXPIRED', page: 0, size: 20 }, expect.any(AbortSignal)));
  fireEvent.change(screen.getByRole('combobox', { name: 'Estado del comprobante' }), { target: { value: 'REJECTED' } });
  await waitFor(() => expect(getTransferProofHistory).toHaveBeenLastCalledWith(
    { reviewStatus: 'REJECTED', bookingStatus: 'EXPIRED', page: 0, size: 20 }, expect.any(AbortSignal)));
  expect(await screen.findByText('Página 1 de 3 · 45 comprobantes')).toBeTruthy();
});

it('informa el vacío y permite reintentar ante un error', async () => {
  getTransferProofHistory.mockRejectedValueOnce(new Error('No pudimos conectarnos.'))
    .mockResolvedValueOnce(pageOf([]));
  renderPage();
  const alert = await screen.findByRole('alert');
  expect(alert).toHaveTextContent('No pudimos conectarnos.');
  fireEvent.click(within(alert).getByRole('button', { name: 'Reintentar' }));
  expect(await screen.findByText('No hay comprobantes para estos filtros.')).toBeTruthy();
});

it('abre el mismo visor del resto del panel para ver y descargar', async () => {
  Object.defineProperty(URL, 'createObjectURL', { value: vi.fn(() => 'blob:historial'), configurable: true });
  Object.defineProperty(URL, 'revokeObjectURL', { value: vi.fn(), configurable: true });
  getTransferProofHistory.mockResolvedValue(pageOf([accepted]));
  fetchTransferProof.mockResolvedValue(new Blob(['png'], { type: 'image/png' }));
  proofFileName.mockReturnValue('comprobante-proof-accepted.png');
  renderPage();
  fireEvent.click(await screen.findByRole('button', { name: /Ver comprobante de Cliente Confirmada/ }));
  const dialog = screen.getByRole('dialog', { name: 'Comprobante de Cliente Confirmada' });
  expect(dialog).toHaveTextContent('Estado: Aceptado');
  expect(await within(dialog).findByAltText('Comprobante de transferencia de Cliente Confirmada')).toBeTruthy();
  expect(fetchTransferProof).toHaveBeenCalledWith('proof-accepted');
  expect(screen.getByRole('link', { name: 'Descargar comprobante' }).getAttribute('download'))
    .toBe('comprobante-proof-accepted.png');
});

const lateReviewable = { ...expired, lateReviewAvailable: true };

it('solo ofrece la revisión tardía en comprobantes pendientes de reservas vencidas', async () => {
  getTransferProofHistory.mockResolvedValue(pageOf([lateReviewable, { ...accepted, lateReviewAvailable: false }]));
  renderPage();
  expect(await screen.findByRole('button', { name: 'Revisar la transferencia vencida de Cliente Vencida' })).toBeTruthy();
  expect(screen.queryByRole('button', { name: 'Revisar la transferencia vencida de Cliente Confirmada' })).toBeNull();
});

it('exige confirmar que se verificó la transferencia y confirma el turno', async () => {
  getTransferProofHistory.mockResolvedValueOnce(pageOf([lateReviewable]))
    .mockResolvedValue(pageOf([{ ...lateReviewable, reviewStatus: 'ACCEPTED', bookingStatus: 'CONFIRMED',
      lateReviewAvailable: false }]));
  approveLateTransfer.mockResolvedValue({ proofId: 'proof-expired', bookingId: expired.bookingId,
    outcome: 'CONFIRMED', bookingStatus: 'CONFIRMED' });
  renderPage();
  fireEvent.click(await screen.findByRole('button', { name: 'Revisar la transferencia vencida de Cliente Vencida' }));
  const dialog = screen.getByRole('dialog', { name: 'Revisar la transferencia vencida de Cliente Vencida' });
  expect(dialog).toHaveTextContent('no se cambia nada y hay que coordinar con la clienta');
  expect(dialog).toHaveTextContent('Importe a verificar');
  const confirm = within(dialog).getByRole('button', { name: 'Confirmar transferencia y turno' });
  expect(confirm).toBeDisabled();
  fireEvent.click(confirm);
  expect(approveLateTransfer).not.toHaveBeenCalled();

  fireEvent.click(within(dialog).getByRole('checkbox',
    { name: 'Verifiqué en la cuenta bancaria que la transferencia se acreditó.' }));
  fireEvent.click(confirm);
  expect(await screen.findByText('Transferencia confirmada. El turno de Cliente Vencida quedó confirmado.')).toBeTruthy();
  expect(approveLateTransfer).toHaveBeenCalledWith('proof-expired');
  expect(screen.queryByRole('dialog')).toBeNull();
  // Se recarga la lista: el comprobante ya figura aceptado y sin la acción.
  await waitFor(() => expect(screen.queryByRole('button', { name: /Revisar la transferencia vencida/ })).toBeNull());
  expect(getTransferProofHistory).toHaveBeenCalledTimes(2);
});

it('si el horario ya no está libre explica que hay que coordinar y no cierra el diálogo', async () => {
  getTransferProofHistory.mockResolvedValue(pageOf([lateReviewable]));
  approveLateTransfer.mockRejectedValue(Object.assign(new Error('El horario ya no está disponible (está ocupado, '
    + 'bloqueado o el servicio o la profesional ya no atienden). La reserva no se confirmó: coordiná manualmente '
    + 'con la clienta'), { status: 409, code: 'LATE_TRANSFER_SLOT_UNAVAILABLE' }));
  renderPage();
  fireEvent.click(await screen.findByRole('button', { name: 'Revisar la transferencia vencida de Cliente Vencida' }));
  const dialog = screen.getByRole('dialog');
  fireEvent.click(within(dialog).getByRole('checkbox'));
  fireEvent.click(within(dialog).getByRole('button', { name: 'Confirmar transferencia y turno' }));
  expect(await within(dialog).findByRole('alert')).toHaveTextContent('La reserva no se confirmó: coordiná manualmente');
  expect(screen.queryByText(/Transferencia confirmada/)).toBeNull();
  expect(screen.getByRole('dialog')).toBeTruthy();
});

it('un reintento de una revisión ya hecha lo informa sin repetir cambios', async () => {
  getTransferProofHistory.mockResolvedValue(pageOf([lateReviewable]));
  approveLateTransfer.mockResolvedValue({ outcome: 'ALREADY_CONFIRMED', bookingStatus: 'CONFIRMED' });
  renderPage();
  fireEvent.click(await screen.findByRole('button', { name: 'Revisar la transferencia vencida de Cliente Vencida' }));
  fireEvent.click(within(screen.getByRole('dialog')).getByRole('checkbox'));
  fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Confirmar transferencia y turno' }));
  expect(await screen.findByText('El turno de Cliente Vencida ya estaba confirmado; no se repitió ningún cambio.'))
    .toBeTruthy();
});
