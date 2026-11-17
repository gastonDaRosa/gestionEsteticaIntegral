import { useCallback, useState } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { getBankTransferSettings, getMyBooking, startMercadoPagoCheckout, uploadTransferProof } from '../../../api/bookingsApi.js';
import { redirectToMercadoPago } from '../../../api/mercadoPagoRedirect.js';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { bookingReference, bookingSteps, isHoldExpired } from '../bookingState.js';
import { whatsappLink } from '../../../config/contact.js';
import useApi from '../../../hooks/useApi.js';
import useNow from '../../../hooks/useNow.js';
import { dateParts, longAppointment } from '../../../utils/dates.js';
import { downloadBookingCalendar, googleCalendarUrl, opensCalendarFiles } from '../../../utils/calendar.js';
import { formatMoney, formatMoneyShort } from '../../../utils/money.js';
import { remainingTime } from '../../../utils/remainingTime.js';
import { bookingStatusInfo } from '../bookingStatus.js';
import BookingProgress from '../components/BookingProgress.jsx';
import CopyField from '../components/CopyField.jsx';
import ProofUpload from '../components/ProofUpload.jsx';
import StatusChip from '../components/StatusChip.jsx';
import Icon from '../../../components/ui/Icon.jsx';

const METHOD_LABELS = {
  NO_UPFRONT: 'Sin anticipo', BANK_TRANSFER: 'Transferencia', CASH: 'Efectivo', MERCADO_PAGO: 'Mercado Pago',
};

function deadlineLabel(heldUntil) {
  const { weekdayLong, day, month } = dateParts(heldUntil);
  return `${weekdayLong} ${day} ${month}, ${heldUntil.slice(11, 16)}`;
}

/** Datos bancarios con botones para copiar y la subida del comprobante. */
function TransferStep({ booking, settings, onUploaded, now }) {
  const { profile } = useAuth();
  const [uploading, setUploading] = useState(false);
  const [error, setError] = useState('');
  const details = booking.transferDetails || (settings?.configured ? settings : null);
  const amount = booking.requestedPaymentAmount ?? booking.agreedDeposit;
  const left = remainingTime(booking.heldUntil, now);
  const reference = [profile?.firstName, profile?.lastName].filter(Boolean).join(' ');

  async function upload(file) {
    setUploading(true);
    setError('');
    try {
      await uploadTransferProof(booking.bookingId, file);
      await onUploaded();
      return true;
    } catch (cause) {
      setError(cause.message || 'No pudimos recibir el comprobante. Intentá nuevamente.');
      return false;
    } finally {
      setUploading(false);
    }
  }

  if (isHoldExpired(booking, now)) {
    return <p className="notice notice--warning">Venció el plazo para presentar el comprobante. Escribile a la estética si ya transferiste.</p>;
  }
  return (
    <section className="detail-card" aria-labelledby="transfer-title">
      <h2 id="transfer-title" className="detail-card__title">Datos para transferir</h2>
      <p className="due-amount">{formatMoneyShort(amount)}</p>
      {left && <p className="deadline">Transferí y subí el comprobante antes del {deadlineLabel(booking.heldUntil)} (quedan {left}).</p>}
      {details ? <>
        <dl className="copy-list">
          <CopyField label="Banco" value={details.bankName} copyable={false} />
          <CopyField label="Titular" value={details.accountHolder} copyable={false} />
          <CopyField label={details.accountType || 'Cuenta'} value={details.accountNumber} />
          <CopyField label="Moneda" value={details.currency} copyable={false} />
          {reference && <CopyField label="Referencia" value={reference} />}
        </dl>
        {details.instructions && <p className="fine-print">{details.instructions}</p>}
        <ProofUpload onSubmit={upload} uploading={uploading} />
        {error && <p className="notice notice--error" role="alert">{error}</p>}
      </> : <p className="notice">Los datos bancarios todavía no están disponibles. Escribile a la estética.</p>}
    </section>
  );
}

function MercadoPagoStep({ booking, initialError, now }) {
  const [opening, setOpening] = useState(false);
  const [error, setError] = useState(initialError || '');
  const left = remainingTime(booking.heldUntil, now);
  // Mercado Pago cobra lo que eligió la clienta: la seña o el total.
  const amount = Number(booking.requestedPaymentAmount ?? booking.agreedPrice);
  const balance = Number(booking.agreedPrice) - amount;

  async function pay() {
    if (opening) return;
    setOpening(true);
    setError('');
    try {
      const checkout = await startMercadoPagoCheckout(booking.bookingId);
      redirectToMercadoPago(checkout.checkoutUrl);
    } catch (cause) {
      setError(cause.code === 'BOOKING_HOLD_EXPIRED'
        ? 'Venció el plazo de esta reserva. Elegí un nuevo horario.'
        : cause.message || 'No pudimos abrir Mercado Pago. Intentá nuevamente.');
    } finally {
      setOpening(false);
    }
  }

  if (isHoldExpired(booking, now)) return <p className="notice notice--warning">Venció el plazo para pagar esta reserva.</p>;
  return (
    <section className="detail-card" aria-labelledby="online-title">
      <h2 id="online-title" className="detail-card__title">Pago en línea</h2>
      <p className="due-amount">{formatMoneyShort(amount)}</p>
      {left && <p className="deadline">Tenés {left} para completar el pago.</p>}
      {balance > 0 && <p className="fine-print">El resto, {formatMoneyShort(balance)}, lo pagás el día del turno.</p>}
      <button className="button button--primary button--block" type="button" onClick={pay} disabled={opening}>
        {opening ? 'Abriendo Mercado Pago…' : 'Pagar con Mercado Pago'}
      </button>
      {error && <p role="alert" className="notice notice--error">{error}</p>}
    </section>
  );
}

/** "Tu turno": estado en pasos, qué falta y hasta cuándo, y los datos del turno. */
export default function BookingDetailsPage() {
  const { bookingId } = useParams();
  const { state } = useLocation();
  const now = useNow();
  const loadBooking = useCallback((signal) => getMyBooking(bookingId, signal), [bookingId]);
  const { data: booking, error: loadError, setData: setBooking } = useApi(loadBooking);
  const error = loadError && (loadError.status === 404
    ? 'No encontramos esta reserva en tu cuenta.' : 'No pudimos cargar esta reserva.');

  const needsBankSettings = booking?.paymentMethod === 'BANK_TRANSFER'
    && booking.status === 'PENDING_PAYMENT' && !booking.transferDetails;
  const bank = useApi(getBankTransferSettings, { enabled: needsBankSettings });
  // Si no se pueden consultar, se muestran como "todavía no disponibles".
  const settings = bank.error ? { configured: false } : bank.data;

  async function reload() {
    // El estado nuevo ("Transferencia en revisión") ya le cuenta a la clienta que llegó.
    setBooking(await getMyBooking(bookingId));
  }

  const whatsapp = booking && whatsappLink(`Hola, te escribo por mi reserva ${bookingReference(booking.bookingId)} `
    + `de ${booking.serviceName}.`);
  const pending = booking?.status === 'PENDING_PAYMENT';
  const [, statusDescription] = booking ? bookingStatusInfo(booking) : [];

  const canAddToCalendar = booking && booking.status !== 'EXPIRED' && !booking.status.startsWith('CANCELLED');
  const hasPaymentStep = pending
    && (booking.paymentMethod === 'MERCADO_PAGO' || booking.paymentMethod === 'BANK_TRANSFER');

  return <section className={`container page-section client-page${hasPaymentStep ? ' client-page--wide' : ''}`}>
    <Link className="back-link" to="/mis-turnos"><Icon name="chevronLeft" size={16} />Mis turnos</Link>
    {error && <div className="notice notice--error" role="alert">{error}</div>}
    {!error && !booking && <p role="status">Cargando reserva…</p>}
    {booking && <>
      {state?.justBooked && <p className="notice notice--success" role="status">
        Listo, te guardamos el horario. {pending ? 'Falta un paso para confirmarlo.' : 'Te avisamos cuando quede confirmado.'}
      </p>}
      {/* En la PC el paso de pago va a la derecha; en el celular queda debajo del estado. */}
      <div className={hasPaymentStep ? 'detail-grid' : 'detail-stack'}>
        <header className="detail-header">
          <h1>{booking.serviceName}</h1>
          <p className="detail-header__when">{longAppointment(booking.startsAt)}</p>
          <p className="detail-header__meta">con {booking.professionalName}</p>
        </header>

        <BookingProgress steps={bookingSteps(booking)} />
        <div className="status-panel" role="status">
          <StatusChip booking={booking} />
          <p>{statusDescription}</p>
        </div>

        {pending && booking.paymentMethod === 'MERCADO_PAGO'
          && <MercadoPagoStep booking={booking} initialError={state?.checkoutError} now={now} />}
        {pending && booking.paymentMethod === 'BANK_TRANSFER'
          && <TransferStep booking={booking} settings={settings} onUploaded={reload} now={now} />}

        <dl className="detail-facts">
          <div><dt>Forma de pago</dt><dd>{METHOD_LABELS[booking.paymentMethod] || 'Cuponera'}</dd></div>
          <div><dt>Precio</dt><dd>{formatMoney(booking.agreedPrice)}</dd></div>
          {Number(booking.agreedDeposit) > 0 && <div><dt>Seña</dt><dd>{formatMoney(booking.agreedDeposit)}</dd></div>}
          <div><dt>Reserva</dt><dd className="mono">{bookingReference(booking.bookingId)}</dd></div>
        </dl>

        <div className="detail-links">
          {canAddToCalendar && (opensCalendarFiles() ? <button type="button" className="text-button"
            onClick={() => downloadBookingCalendar(booking)}>
            <Icon name="calendarPlus" size={18} />Agregar al calendario</button> : <>
            <a className="text-button" href={googleCalendarUrl(booking)} target="_blank" rel="noreferrer">
              <Icon name="calendarPlus" size={18} />Agregar a Google Calendar</a>
            <button type="button" className="text-button text-button--quiet"
              onClick={() => downloadBookingCalendar(booking)}>Otro calendario (.ics)</button>
          </>)}
          {whatsapp && <a className="text-button" href={whatsapp} target="_blank" rel="noreferrer">
            <Icon name="chat" size={18} />Escribir por WhatsApp</a>}
        </div>
      </div>
    </>}
  </section>;
}
