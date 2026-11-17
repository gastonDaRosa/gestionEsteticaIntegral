import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { getMyBooking } from '../../../api/bookingsApi.js';
import BookingStatus from '../components/BookingStatus.jsx';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import '../../../styles/booking.css';

const POLL_INTERVAL_MS = 2500;
const MAX_ATTEMPTS = 11;
const FINAL_BOOKING_STATES = new Set([
  'CONFIRMED', 'EXPIRED', 'PAYMENT_REJECTED', 'CANCELLED_BY_CLIENT',
  'CANCELLED_BY_BUSINESS', 'ATTENDED', 'NO_SHOW',
]);
const FINAL_PAYMENT_STATES = new Set([
  'APPROVED', 'APPROVED_BUT_BLOCKED', 'REJECTED', 'REFUNDED', 'COMPENSATED',
]);

const MESSAGES = {
  aprobado: 'Mercado Pago recibió el pago. Esperamos su verificación segura antes de confirmar el turno.',
  pendiente: 'Mercado Pago informó que la operación continúa pendiente.',
  rechazado: 'El intento de pago no se completó. Verificaremos el estado real antes de liberar la reserva.',
};

function isFinal(booking) {
  // An expired hold with a still-pending Mercado Pago payment is not final:
  // the signed webhook may arrive afterwards and either confirm the free slot
  // or create an approved-but-blocked incident for administrative resolution.
  if (booking?.paymentMethod === 'MERCADO_PAGO'
      && booking?.status === 'EXPIRED'
      && booking?.paymentStatus === 'PENDING') return false;
  return FINAL_BOOKING_STATES.has(booking?.status)
    || FINAL_PAYMENT_STATES.has(booking?.paymentStatus);
}
function money(value) {
  return new Intl.NumberFormat('es-UY', { style: 'currency', currency: 'UYU' })
    .format(Number(value));
}

export default function MercadoPagoReturnPage() {
  const { bookingId, result } = useParams();
  const location = useLocation();
  const navigate = useNavigate();
  const [booking, setBooking] = useState(null);
  const [error, setError] = useState('');
  const [finishedPolling, setFinishedPolling] = useState(false);

  useEffect(() => {
    let active = true;
    let attempts = 0;
    let timer;
    const controller = new AbortController();
    const returnTo = location.pathname + location.search;

    async function refresh() {
      attempts += 1;
      try {
        const latest = await getMyBooking(bookingId, controller.signal);
        if (!active) return;
        setBooking(latest);
        setError('');
        if (isFinal(latest)) {
          setFinishedPolling(true);
          return;
        }
      } catch (cause) {
        if (!active || controller.signal.aborted) return;
        if (cause.status === 401) {
          navigate('/ingresar?returnTo=' + encodeURIComponent(returnTo), { replace: true });
          return;
        }
        setError('No pudimos consultar el estado en este momento. Volveremos a intentarlo.');
      }

      if (attempts < MAX_ATTEMPTS) {
        timer = window.setTimeout(refresh, POLL_INTERVAL_MS);
      } else {
        setFinishedPolling(true);
      }
    }

    refresh();
    return () => {
      active = false;
      controller.abort();
      window.clearTimeout(timer);
    };
  }, [bookingId, location.pathname, location.search, navigate]);

  const stillVerifying = !isFinal(booking);

  return <section className="container page-section booking-page">
    <PageHeading title="Resultado del pago" description="Consultá el estado real de tu reserva." />
    <div className="booking-success" aria-live="polite">
      {stillVerifying && <h2>Estamos verificando tu pago</h2>}
      <p>{MESSAGES[result] || 'Estamos consultando el resultado informado por Mercado Pago.'}</p>
      <p>El retorno a esta página no confirma el turno. El estado proviene de la verificación del backend.</p>
      {booking && <>
        <BookingStatus booking={booking} />
        <dl>
          <div><dt>Tratamiento</dt><dd>{booking.serviceName}</dd></div>
          <div><dt>Profesional</dt><dd>{booking.professionalName}</dd></div>
          <div><dt>Fecha y hora</dt><dd>{new Date(booking.startsAt).toLocaleString('es-UY', {
            dateStyle: 'full', timeStyle: 'short',
          })}</dd></div>
          <div><dt>Importe</dt><dd>{money(booking.requestedPaymentAmount ?? booking.agreedPrice)}</dd></div>
          <div><dt>Medio de pago</dt><dd>Mercado Pago</dd></div>
          <div><dt>Número de reserva</dt><dd>{booking.bookingId}</dd></div>
        </dl>
      </>}
      {error && <p className="booking-alert" role="alert">{error}</p>}
      {finishedPolling && stillVerifying && <p role="status">
        El pago continúa en verificación. Podés consultar el resultado más tarde desde Mis turnos.
      </p>}
      <div className="booking-actions">
        <Link className="button button--primary" to={'/mis-turnos/' + bookingId}>
          Ver detalle de la reserva
        </Link>
        <Link className="button button--secondary" to="/mis-turnos">Volver a Mis turnos</Link>
      </div>
    </div>
  </section>;
}
