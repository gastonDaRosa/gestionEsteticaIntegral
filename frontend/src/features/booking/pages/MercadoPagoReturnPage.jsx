import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { getMyBooking } from '../../../api/bookingsApi.js';
import { bookingReference } from '../bookingState.js';
import { bookingStatusInfo, bookingTone, TONES } from '../bookingStatus.js';
import StatusChip from '../components/StatusChip.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import { longAppointment } from '../../../utils/dates.js';
import { formatMoney } from '../../../utils/money.js';

const POLL_INTERVAL_MS = 2500;
const MAX_ATTEMPTS = 11;
const FINAL_BOOKING_STATES = new Set([
  'CONFIRMED', 'EXPIRED', 'PAYMENT_REJECTED', 'CANCELLED_BY_CLIENT',
  'CANCELLED_BY_BUSINESS', 'ATTENDED', 'NO_SHOW',
]);
const FINAL_PAYMENT_STATES = new Set([
  'APPROVED', 'APPROVED_BUT_BLOCKED', 'REJECTED', 'REFUNDED', 'COMPENSATED',
]);

// Lo que dice la URL de retorno solo se usa para el texto mientras se verifica: no es confiable.
const MESSAGES = {
  aprobado: 'Mercado Pago nos avisó que recibió el pago. Lo estamos verificando para confirmar tu turno.',
  pendiente: 'Mercado Pago informó que la operación sigue pendiente. Te avisamos apenas se acredite.',
  rechazado: 'Mercado Pago informó que el pago no se completó. Estamos verificando el estado real.',
};

function isFinal(booking) {
  if (booking?.paymentStatus === 'APPROVED' && booking.paymentContinuationStatus === 'PENDING') return false;
  // Una retención vencida con un pago de Mercado Pago todavía pendiente no es un resultado definitivo:
  // el webhook firmado puede llegar después y permitir confirmar el horario si continúa disponible
  // o generar una incidencia de pago aprobado sin horario para su resolución administrativa.
  if (booking?.paymentMethod === 'MERCADO_PAGO'
      && booking?.status === 'EXPIRED'
      && booking?.paymentStatus === 'PENDING') return false;
  return FINAL_BOOKING_STATES.has(booking?.status)
    || FINAL_PAYMENT_STATES.has(booking?.paymentStatus);
}

/** Icono grande del resultado: reloj girando mientras se verifica, y después según el estado. */
function ResultIcon({ verifying, tone }) {
  if (verifying) return <span className="payment-result__icon payment-result__icon--verifying" aria-hidden="true" />;
  const name = tone === TONES.OK ? 'check' : tone === TONES.CLOSED ? 'alert' : 'clock';
  return <span className={`payment-result__icon payment-result__icon--${tone}`} aria-hidden="true">
    <Icon name={name} size={32} />
  </span>;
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
  const awaitingReservation = booking?.paymentStatus === 'APPROVED' && booking.paymentContinuationStatus === 'PENDING';
  const [title, description] = booking ? bookingStatusInfo(booking) : [];
  const paid = booking && Number(booking.requestedPaymentAmount ?? booking.agreedPrice);

  return <section className="container page-section client-page payment-result">
    <div className="payment-result__header" aria-live="polite">
      <ResultIcon verifying={stillVerifying} tone={booking ? bookingTone(booking) : TONES.WAITING} />
      <h1>{awaitingReservation ? 'Pago aprobado, turno pendiente' : stillVerifying ? 'Estamos verificando tu pago' : title}</h1>
      <p>{stillVerifying && !awaitingReservation ? (MESSAGES[result] || 'Estamos consultando el resultado del pago.') : description}</p>
      {stillVerifying && !finishedPolling && <p className="fine-print">Esto suele tardar unos segundos. No hace falta que recargues.</p>}
    </div>

    {error && <p className="notice notice--error" role="alert">{error}</p>}
    {finishedPolling && stillVerifying && <p className="notice notice--warning" role="status">
      {awaitingReservation ? 'Tu pago está aprobado. La confirmación del turno sigue pendiente; no vuelvas a pagar.'
        : 'El pago continúa en verificación. Te avisamos cuando se acredite, y podés verlo en Mis turnos.'}
    </p>}

    {booking && <section className="summary-card" aria-label="Resumen de la reserva">
      <StatusChip booking={booking} />
      <p className="summary-card__service">{booking.serviceName}</p>
      <p className="summary-card__when">{longAppointment(booking.startsAt)}</p>
      <p className="summary-card__meta">con {booking.professionalName}</p>
      <dl className="detail-facts">
        <div><dt>{booking.status === 'CONFIRMED' ? 'Pagaste' : 'Importe'}</dt><dd>{formatMoney(paid)}</dd></div>
        <div><dt>Reserva</dt><dd className="mono">{bookingReference(booking.bookingId)}</dd></div>
      </dl>
    </section>}

    <div className="payment-result__actions">
      <Link className="button button--primary button--block" to={'/mis-turnos/' + bookingId}>Ver mi turno</Link>
      <Link className="button button--secondary button--block" to="/mis-turnos">Ir a Mis turnos</Link>
    </div>
    <p className="fine-print">Volver de Mercado Pago no confirma el turno por sí solo: lo confirma la verificación del cobro.</p>
  </section>;
}
