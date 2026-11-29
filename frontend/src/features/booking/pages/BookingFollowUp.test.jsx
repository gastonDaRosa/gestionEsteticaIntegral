import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import MyBookingsPage from './MyBookingsPage.jsx';
import BookingDetailsPage from './BookingDetailsPage.jsx';
import {
  cancelMyBooking, fetchTransferProof, getMyBooking, getMyBookings, getOnlinePaymentAttempts, proofFileName, uploadTransferProof,
} from '../../../api/bookingsApi.js';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { ApiError } from '../../../api/httpClient.js';

vi.mock('../../../auth/AuthContext.jsx', () => ({ useAuth: vi.fn() }));
vi.mock('../../../api/bookingsApi.js', () => ({
  getMyBookings: vi.fn(),
  getOnlinePaymentAttempts: vi.fn(),
  getMyBooking: vi.fn(),
  getBankTransferSettings: vi.fn(),
  uploadTransferProof: vi.fn(),
  startMercadoPagoCheckout: vi.fn(),
  fetchTransferProof: vi.fn(),
  proofFileName: vi.fn(),
  cancelMyBooking: vi.fn(),
}));

const bookingId = '223e4567-e89b-42d3-a456-426614174000';
const booking = {
  bookingId, serviceId: 'service-1', serviceName: 'Depilación', professionalName: 'Leniza',
  startsAt: '2035-06-08T10:00:00', endsAt: '2035-06-08T11:00:00',
  heldUntil: '2035-06-07T10:00:00', agreedPrice: 1000, agreedDeposit: 200, requestedPaymentAmount: 200,
  paymentMethod: 'BANK_TRANSFER', status: 'PENDING_PAYMENT',
  transferDetails: {
    bankName: 'Banco de prueba', accountHolder: 'Leniza Acuña',
    accountType: 'Caja de ahorro', accountNumber: '12345', currency: 'UYU', instructions: '',
  },
};
const past = { ...booking, bookingId: '323e4567-e89b-42d3-a456-426614174000', serviceName: 'Masaje',
  startsAt: '2020-01-10T15:00:00', status: 'ATTENDED', paymentMethod: 'CASH', transferDetails: null };

beforeEach(() => useAuth.mockReturnValue({ profile: { firstName: 'Sofía', lastName: 'Pérez' } }));
beforeEach(() => getOnlinePaymentAttempts.mockResolvedValue({
  bookingId, amount: 200, currency: 'UYU', heldUntil: booking.heldUntil, canContinue: true, attempts: [],
}));
afterEach(() => vi.resetAllMocks());

function open(path = '/mis-turnos') {
  return render(<MemoryRouter initialEntries={[path]}><Routes>
    <Route path="/mis-turnos" element={<MyBookingsPage />} />
    <Route path="/mis-turnos/:bookingId" element={<BookingDetailsPage />} />
    <Route path="/tratamientos/:id" element={<p>Tratamiento elegido</p>} />
    <Route path="/mis-turnos/:bookingId/reprogramar" element={<p>Elegir nuevo horario</p>} />
  </Routes></MemoryRouter>);
}

it('separa próximos y anteriores y permite repetir un servicio realizado', async () => {
  getMyBookings.mockResolvedValue([past, booking]);
  open();
  expect(await screen.findByRole('link', { name: 'Depilación' })).toBeTruthy();
  expect(screen.getByText('Pendiente de comprobante')).toBeTruthy();
  // Falta el comprobante: va arriba, destacada y con el botón para resolverlo.
  const urgent = screen.getByRole('region', { name: 'Requieren acción' });
  expect(within(urgent).getByRole('link', { name: 'Subir comprobante: Depilación' }).getAttribute('href'))
    .toBe('/mis-turnos/' + bookingId);
  expect(screen.queryByRole('link', { name: 'Masaje' })).toBeNull();
  fireEvent.click(screen.getByRole('button', { name: 'Anteriores (1)' }));
  expect(screen.getByRole('link', { name: 'Masaje' })).toBeTruthy();
  fireEvent.click(screen.getByRole('link', { name: 'Reservar de nuevo Masaje' }));
  expect(screen.getByText('Tratamiento elegido')).toBeTruthy();
});

it('muestra pasos, importe y datos para copiar, y recibe el comprobante sin confirmar el pago', async () => {
  getMyBookings.mockResolvedValue([booking]);
  getMyBooking.mockResolvedValueOnce(booking).mockResolvedValueOnce({
    ...booking, status: 'PENDING_TRANSFER_VALIDATION',
  });
  uploadTransferProof.mockResolvedValue({ proofId: '423e4567-e89b-42d3-a456-426614174000' });
  open();

  fireEvent.click(await screen.findByRole('link', { name: 'Depilación' }));
  const progress = await screen.findByRole('list', { name: 'Avance de la reserva' });
  expect(within(progress).getByText('Pago')).toHaveAttribute('aria-current', 'step');
  expect(screen.getByText('Banco de prueba')).toBeTruthy();
  expect(screen.getByRole('button', { name: 'Copiar caja de ahorro' })).toBeTruthy();
  expect(screen.getByText('Sofía Pérez')).toBeTruthy();
  expect(screen.getByText('223E4567')).toBeTruthy();

  const file = new File(['%PDF-1.4'], 'comprobante.pdf', { type: 'application/pdf' });
  fireEvent.change(screen.getByLabelText(/Comprobante de transferencia/), { target: { files: [file] } });
  expect(screen.getByText('comprobante.pdf')).toBeTruthy();
  fireEvent.click(screen.getByRole('button', { name: 'Enviar comprobante' }));
  expect(await screen.findByText('Transferencia en revisión')).toBeTruthy();
  expect(screen.getByText(/Recibimos el comprobante/)).toBeTruthy();
  expect(uploadTransferProof).toHaveBeenCalledWith(bookingId, file);
  expect(screen.queryByRole('button', { name: 'Enviar comprobante' })).toBeNull();
});

/** Elige un archivo y lo envía desde el detalle de la reserva. */
async function sendProof() {
  const input = await screen.findByLabelText(/Comprobante de transferencia/);
  const file = new File(['%PDF-1.4'], 'comprobante.pdf', { type: 'application/pdf' });
  fireEvent.change(input, { target: { files: [file] } });
  fireEvent.click(screen.getByRole('button', { name: 'Enviar comprobante' }));
  return file;
}

describe('resultado al enviar el comprobante', () => {
  it('si el archivo es rechazado muestra el motivo y permite elegir otro, sin recargar la reserva', async () => {
    getMyBooking.mockResolvedValue(booking);
    uploadTransferProof.mockRejectedValue(new ApiError(
      'No pudimos leer el comprobante: el archivo está dañado o incompleto.', 422, 'PROOF_UNREADABLE'));
    open('/mis-turnos/' + bookingId);
    await sendProof();
    expect(await screen.findByRole('alert')).toHaveTextContent('el archivo está dañado o incompleto');
    expect(screen.getByRole('button', { name: 'Enviar comprobante' })).toBeEnabled();
    expect(screen.queryByRole('button', { name: 'Actualizar estado' })).toBeNull();
    expect(getMyBooking).toHaveBeenCalledTimes(1);
  });

  it('si la reserva ya no lo admite muestra el motivo y su estado actual', async () => {
    getMyBooking.mockResolvedValueOnce(booking).mockResolvedValueOnce({ ...booking, status: 'EXPIRED' });
    uploadTransferProof.mockRejectedValue(new ApiError(
      'El plazo para presentar el comprobante venció', 422, 'TRANSFER_HOLD_EXPIRED'));
    open('/mis-turnos/' + bookingId);
    await sendProof();
    expect(await screen.findByRole('alert')).toHaveTextContent('El plazo para presentar el comprobante venció');
    await vi.waitFor(() => expect(getMyBooking).toHaveBeenCalledTimes(2));
    expect(screen.queryByRole('button', { name: 'Enviar comprobante' })).toBeNull();
  });

  it('si el servidor no pudo guardarlo lo explica y permite reintentar', async () => {
    getMyBooking.mockResolvedValue(booking);
    uploadTransferProof.mockRejectedValueOnce(new ApiError('Ocurrió un error inesperado', 500))
      .mockResolvedValueOnce({ proofId: 'proof-1', bookingStatus: 'PENDING_TRANSFER_VALIDATION' });
    open('/mis-turnos/' + bookingId);
    await sendProof();
    expect(await screen.findByRole('alert'))
      .toHaveTextContent('No pudimos guardar el comprobante. Intentá nuevamente en unos minutos.');
    getMyBooking.mockResolvedValue({ ...booking, status: 'PENDING_TRANSFER_VALIDATION' });
    fireEvent.click(screen.getByRole('button', { name: 'Enviar comprobante' }));
    expect(await screen.findByText('Transferencia en revisión')).toBeTruthy();
    expect(uploadTransferProof).toHaveBeenCalledTimes(2);
  });

  it('si se corta la conexión pide actualizar el estado antes de reenviar', async () => {
    getMyBooking.mockResolvedValueOnce(booking)
      .mockResolvedValueOnce({ ...booking, status: 'PENDING_TRANSFER_VALIDATION' });
    uploadTransferProof.mockRejectedValue(new ApiError('Sin conexión', 0, 'NETWORK_ERROR'));
    open('/mis-turnos/' + bookingId);
    await sendProof();
    expect(await screen.findByRole('alert'))
      .toHaveTextContent('No pudimos confirmar si tu comprobante llegó. Actualizá el estado antes de volver a enviarlo.');
    fireEvent.click(screen.getByRole('button', { name: 'Actualizar estado' }));
    expect(await screen.findByText('Transferencia en revisión')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Enviar comprobante' })).toBeNull();
    expect(uploadTransferProof).toHaveBeenCalledTimes(1);
  });

  it('si llegó pero no se pudo actualizar la reserva, avisa que se recibió y no pide enviarlo otra vez', async () => {
    getMyBooking.mockResolvedValueOnce(booking).mockRejectedValueOnce(new ApiError('Sin conexión', 0, 'NETWORK_ERROR'))
      .mockResolvedValueOnce({ ...booking, status: 'PENDING_TRANSFER_VALIDATION', transferProofs: [] });
    uploadTransferProof.mockResolvedValue({ proofId: 'proof-1', bookingStatus: 'PENDING_TRANSFER_VALIDATION' });
    open('/mis-turnos/' + bookingId);
    await sendProof();

    const notice = await screen.findByText(/Recibimos tu comprobante\. No pudimos actualizar el resto de la reserva/);
    expect(notice).toHaveTextContent('No hace falta enviarlo otra vez.');
    expect(screen.getByText('Transferencia en revisión')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Enviar comprobante' })).toBeNull();
    expect(screen.queryByRole('alert')).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: 'Actualizar estado' }));
    await vi.waitFor(() => expect(screen.queryByText(/No pudimos actualizar el resto de la reserva/)).toBeNull());
    expect(screen.getByText('Transferencia en revisión')).toBeTruthy();
    expect(uploadTransferProof).toHaveBeenCalledTimes(1);
  });

  it('si actualizar vuelve a fallar lo informa y mantiene el comprobante como recibido', async () => {
    getMyBooking.mockResolvedValueOnce(booking).mockRejectedValue(new ApiError('Sin conexión', 0, 'NETWORK_ERROR'));
    uploadTransferProof.mockResolvedValue({ proofId: 'proof-1', bookingStatus: 'PENDING_TRANSFER_VALIDATION' });
    open('/mis-turnos/' + bookingId);
    await sendProof();
    fireEvent.click(await screen.findByRole('button', { name: 'Actualizar estado' }));
    expect(await screen.findByText(/seguimos sin poder hacerlo/)).toBeTruthy();
    expect(screen.getByText('Transferencia en revisión')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Enviar comprobante' })).toBeNull();
  });
});

it('rechaza un comprobante de más de 10 MB antes de enviarlo', async () => {
  getMyBooking.mockResolvedValue(booking);
  open('/mis-turnos/' + bookingId);
  const input = await screen.findByLabelText(/Comprobante de transferencia/);
  const big = new File(['x'], 'foto.jpg', { type: 'image/jpeg' });
  Object.defineProperty(big, 'size', { value: 11 * 1024 * 1024 });
  fireEvent.change(input, { target: { files: [big] } });
  expect(screen.getByRole('alert')).toHaveTextContent('más de 10 MB');
  expect(screen.getByRole('button', { name: 'Enviar comprobante' })).toBeDisabled();
});

it.each([
  ['PAYMENT_REJECTED', 'REJECTED', 'Pago rechazado'],
  ['EXPIRED', 'APPROVED_BUT_BLOCKED', 'Pago aprobado, turno no disponible'],
])('muestra el estado %s en Mis turnos y en el detalle, sin acciones de pago', async (status, paymentStatus, title) => {
  const current = { ...booking, paymentMethod: 'MERCADO_PAGO', transferDetails: null,
    status, paymentStatus, paymentStatusReason: 'Requiere revisión' };
  getMyBookings.mockResolvedValue([current]);
  getMyBooking.mockResolvedValue(current);
  open();

  fireEvent.click(await screen.findByRole('button', { name: 'Anteriores (1)' }));
  expect(screen.getByText(title)).toBeTruthy();
  fireEvent.click(screen.getByRole('link', { name: 'Depilación' }));
  expect(await screen.findByText(title)).toBeTruthy();
  expect(screen.queryByRole('list', { name: 'Avance de la reserva' })).toBeNull();
  expect(screen.queryByRole('button', { name: /^Pagar .* con Mercado Pago$/ })).toBeNull();
});

it('al llegar recién reservado lo confirma y muestra el error de Mercado Pago para reintentar', async () => {
  const online = { ...booking, paymentMethod: 'MERCADO_PAGO', transferDetails: null };
  getMyBooking.mockResolvedValue(online);
  render(<MemoryRouter initialEntries={[{ pathname: '/mis-turnos/' + bookingId,
    state: { justBooked: true, checkoutError: 'Mercado Pago no respondió.' } }]}>
    <Routes><Route path="/mis-turnos/:bookingId" element={<BookingDetailsPage />} /></Routes>
  </MemoryRouter>);
  expect(await screen.findByText(/te guardamos el horario/)).toBeTruthy();
  expect(screen.getByRole('alert')).toHaveTextContent('Mercado Pago no respondió.');
  expect(await screen.findByRole('button', { name: /^Pagar .* con Mercado Pago$/ })).toBeEnabled();
  // Fuera del iPhone, Google Calendar con el turno cargado; el .ics queda como alternativa.
  expect(screen.getByRole('link', { name: 'Agregar a Google Calendar' }).getAttribute('href'))
    .toContain('calendar.google.com');
  expect(screen.getByRole('button', { name: 'Otro calendario (.ics)' })).toBeTruthy();
});

const sentProof = { proofId: 'proof-1', reviewStatus: 'ACCEPTED', submittedAt: '2035-06-01T09:30:00' };

function mockObjectUrls() {
  Object.defineProperty(URL, 'createObjectURL', { value: vi.fn(() => 'blob:mi-comprobante'), configurable: true });
  Object.defineProperty(URL, 'revokeObjectURL', { value: vi.fn(), configurable: true });
}

it('después de confirmado muestra el comprobante debajo de los calendarios, solo para ver y descargar', async () => {
  mockObjectUrls();
  getMyBooking.mockResolvedValue({ ...booking, status: 'CONFIRMED', transferProofs: [sentProof] });
  fetchTransferProof.mockResolvedValue(new Blob(['png'], { type: 'image/png' }));
  proofFileName.mockReturnValue('comprobante-proof-1.png');
  open('/mis-turnos/' + bookingId);

  const panel = (await screen.findByRole('heading', { name: 'Comprobante enviado' })).closest('section');
  const calendar = screen.getByRole('link', { name: /Agregar a Google Calendar/ });
  expect(calendar.compareDocumentPosition(panel) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  expect(panel).toHaveTextContent('Aceptado');
  expect(panel).toHaveTextContent('no se puede reemplazar ni borrar');
  // Sin controles para cambiarlo.
  expect(screen.queryByLabelText(/Comprobante de transferencia/)).toBeNull();
  expect(screen.queryByRole('button', { name: /Enviar comprobante|Reemplazar|Eliminar/ })).toBeNull();
  expect(fetchTransferProof).not.toHaveBeenCalled();

  fireEvent.click(within(panel).getByRole('button', { name: 'Ver comprobante' }));
  expect(await within(panel).findByAltText('Comprobante de transferencia enviado')).toBeTruthy();
  expect(fetchTransferProof).toHaveBeenCalledWith('proof-1');
  const download = within(panel).getByRole('link', { name: 'Descargar comprobante' });
  expect(download.getAttribute('href')).toBe('blob:mi-comprobante');
  expect(download.getAttribute('download')).toBe('comprobante-proof-1.png');
  fireEvent.click(within(panel).getByRole('button', { name: 'Ocultar comprobante' }));
  expect(within(panel).queryByAltText('Comprobante de transferencia enviado')).toBeNull();
});

it('distingue varios comprobantes e informa si un archivo no está disponible', async () => {
  getMyBooking.mockResolvedValue({ ...booking, status: 'PENDING_TRANSFER_VALIDATION', transferProofs: [
    { proofId: 'proof-old', reviewStatus: 'REJECTED', submittedAt: '2035-06-01T09:30:00' },
    { proofId: 'proof-new', reviewStatus: 'PENDING', submittedAt: '2035-06-02T09:30:00' },
  ] });
  fetchTransferProof.mockRejectedValue(Object.assign(
    new Error('El archivo del comprobante no está disponible'), { status: 404, code: 'PROOF_FILE_MISSING' }));
  open('/mis-turnos/' + bookingId);

  const panel = (await screen.findByRole('heading', { name: 'Comprobantes enviados' })).closest('section');
  expect(panel).toHaveTextContent('Comprobante 1 de 2 · Rechazado');
  expect(panel).toHaveTextContent('Comprobante 2 de 2 · En revisión');
  fireEvent.click(within(panel).getByRole('button', { name: 'Ver comprobante 2 de 2' }));
  expect(await within(panel).findByRole('alert')).toHaveTextContent('El archivo del comprobante no está disponible');
  expect(fetchTransferProof).toHaveBeenCalledWith('proof-new');
  expect(within(panel).queryByRole('link', { name: 'Descargar comprobante' })).toBeNull();
});

it('sin comprobantes enviados no muestra la sección', async () => {
  getMyBooking.mockResolvedValue({ ...past, transferProofs: [] });
  open('/mis-turnos/' + past.bookingId);
  expect(await screen.findByRole('heading', { name: 'Masaje' })).toBeTruthy();
  expect(screen.queryByRole('heading', { name: /Comprobantes? enviados?/ })).toBeNull();
});

describe('cancelar el turno (CU14)', () => {
  const confirmed = { ...booking, status: 'CONFIRMED', heldUntil: null, transferDetails: null,
    paymentStatus: 'APPROVED' };

  it('pide confirmación con las consecuencias y no cancela si la clienta vuelve atrás', async () => {
    getMyBooking.mockResolvedValue(confirmed);
    open('/mis-turnos/' + bookingId);
    fireEvent.click(await screen.findByRole('button', { name: 'Cancelar turno' }));

    const dialog = screen.getByRole('dialog', { name: '¿Cancelar tu turno?' });
    expect(within(dialog).getByText(/se libera/)).toBeTruthy();
    expect(within(dialog).getByText(/devolución o dejarlo a favor/)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Volver' }));

    expect(screen.queryByRole('dialog')).toBeNull();
    expect(cancelMyBooking).not.toHaveBeenCalled();
  });

  it('al confirmar cancela, muestra el estado nuevo y ya no ofrece cancelar', async () => {
    getMyBooking.mockResolvedValue(confirmed);
    cancelMyBooking.mockResolvedValue({ booking: { ...confirmed, status: 'CANCELLED_BY_CLIENT' }, noticeQueued: true });
    open('/mis-turnos/' + bookingId);
    fireEvent.click(await screen.findByRole('button', { name: 'Cancelar turno' }));
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Sí, cancelar turno' }));

    expect(await screen.findByText('Cancelaste el turno. Ya le avisamos a la estética.')).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Reservar otro horario' }).getAttribute('href')).toBe('/tratamientos/service-1');
    expect(cancelMyBooking).toHaveBeenCalledWith(bookingId);
    expect(screen.getByText('Reserva cancelada')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Cancelar turno' })).toBeNull();
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('si el servidor lo rechaza muestra su mensaje y recarga la reserva', async () => {
    // La reserva cambió en el servidor mientras la clienta tenía la página abierta.
    getMyBooking.mockResolvedValueOnce(confirmed).mockResolvedValueOnce({ ...confirmed, status: 'ATTENDED' });
    cancelMyBooking.mockRejectedValue(Object.assign(new Error('Esta reserva ya no se puede cancelar.'), { status: 409 }));
    open('/mis-turnos/' + bookingId);
    fireEvent.click(await screen.findByRole('button', { name: 'Cancelar turno' }));
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Sí, cancelar turno' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Esta reserva ya no se puede cancelar.');
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(getMyBooking).toHaveBeenCalledTimes(2);
    expect(await screen.findByText('Atención realizada')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Cancelar turno' })).toBeNull();
  });

  it('un error de conexión se muestra dentro de la confirmación para reintentar', async () => {
    getMyBooking.mockResolvedValue(confirmed);
    cancelMyBooking.mockRejectedValue(Object.assign(new Error('Sin conexión.'), { status: 0 }));
    open('/mis-turnos/' + bookingId);
    fireEvent.click(await screen.findByRole('button', { name: 'Cancelar turno' }));
    const dialog = screen.getByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Sí, cancelar turno' }));

    expect(await within(dialog).findByRole('alert')).toHaveTextContent('Sin conexión.');
    expect(within(dialog).getByRole('button', { name: 'Sí, cancelar turno' })).toBeEnabled();
  });

  it('con menos de 24 horas no muestra los botones y explica que se cambia con la estética', async () => {
    const soon = new Date(Date.now() + 3 * 60 * 60 * 1000);
    const local = new Date(soon.getTime() - soon.getTimezoneOffset() * 60000).toISOString().slice(0, 19);
    getMyBooking.mockResolvedValue({ ...confirmed, startsAt: local });
    open('/mis-turnos/' + bookingId);

    expect(await screen.findByText(/ya no se puede cancelar ni reprogramar desde acá/)).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Cancelar turno' })).toBeNull();
    expect(screen.queryByRole('link', { name: 'Reprogramar turno' })).toBeNull();
  });
});

describe('reprogramar el turno (CU15)', () => {
  const confirmed = { ...booking, status: 'CONFIRMED', heldUntil: null, transferDetails: null,
    paymentStatus: 'APPROVED', clientRescheduleCount: 0 };

  it('ofrece reprogramar junto a cancelar y lleva a elegir el nuevo horario', async () => {
    getMyBooking.mockResolvedValue(confirmed);
    open('/mis-turnos/' + bookingId);

    fireEvent.click(await screen.findByRole('link', { name: 'Reprogramar turno' }));
    expect(screen.getByText('Elegir nuevo horario')).toBeTruthy();
  });

  it('si ya lo reprogramó, solo ofrece cancelar y explica por qué', async () => {
    getMyBooking.mockResolvedValue({ ...confirmed, clientRescheduleCount: 1 });
    open('/mis-turnos/' + bookingId);

    expect(await screen.findByText(/Ya reprogramaste este turno una vez/)).toBeTruthy();
    expect(screen.queryByRole('link', { name: 'Reprogramar turno' })).toBeNull();
    expect(screen.getByRole('button', { name: 'Cancelar turno' })).toBeTruthy();
  });

  it('una solicitud pendiente de pago no ofrece reprogramar', async () => {
    getMyBooking.mockResolvedValue(booking);
    open('/mis-turnos/' + bookingId);

    expect(await screen.findByRole('button', { name: 'Cancelar turno' })).toBeTruthy();
    expect(screen.queryByRole('link', { name: 'Reprogramar turno' })).toBeNull();
  });

  it('al volver de reprogramar muestra el resultado', async () => {
    getMyBooking.mockResolvedValue({ ...confirmed, clientRescheduleCount: 1 });
    render(<MemoryRouter initialEntries={[{ pathname: '/mis-turnos/' + bookingId,
      state: { rescheduled: { noticeQueued: true } } }]}><Routes>
      <Route path="/mis-turnos/:bookingId" element={<BookingDetailsPage />} />
    </Routes></MemoryRouter>);

    expect(await screen.findByText('Listo, cambiamos tu turno. Ya le avisamos a la estética.')).toBeTruthy();
  });
});
