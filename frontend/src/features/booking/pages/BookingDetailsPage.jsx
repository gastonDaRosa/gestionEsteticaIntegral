import { useCallback, useState } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import {
  cancelMyBooking, getBankTransferSettings, getMyBooking, uploadTransferProof,
} from '../../../api/bookingsApi.js';
import OnlinePaymentPanel from '../components/OnlinePaymentPanel.jsx';
import { useAuth } from '../../../auth/AuthContext.jsx';
import {
  availableActions, bookingReference, bookingSteps, changeDeadlineLabel, isHoldExpired, paymentSummary,
} from '../bookingState.js';
import { whatsappLink } from '../../../config/contact.js';
import useApi from '../../../hooks/useApi.js';
import useNow from '../../../hooks/useNow.js';
import { dateParts, longAppointment } from '../../../utils/dates.js';
import { downloadBookingCalendar, googleCalendarUrl, opensCalendarFiles } from '../../../utils/calendar.js';
import { formatMoneyShort } from '../../../utils/money.js';
import { remainingTime } from '../../../utils/remainingTime.js';
import { bookingStatusInfo } from '../bookingStatus.js';
import { classifyUploadError } from '../proofUploadErrors.js';
import BookingProgress from '../components/BookingProgress.jsx';
import CancelBookingDialog from '../components/CancelBookingDialog.jsx';
import CopyField from '../components/CopyField.jsx';
import ProofUpload from '../components/ProofUpload.jsx';
import StatusChip from '../components/StatusChip.jsx';
import TransferProofsPanel from '../components/TransferProofsPanel.jsx';
import Button from '../../../components/ui/Button.jsx';
import Icon from '../../../components/ui/Icon.jsx';

function deadlineLabel(heldUntil) {
  const { weekdayLong, day, month } = dateParts(heldUntil);
  return `${weekdayLong} ${day} ${month}, ${heldUntil.slice(11, 16)}`;
}

/**
 * Datos bancarios con botones para copiar y la subida del comprobante. Un error al subir se explica
 * según su causa; si el comprobante llegó, la actualización posterior la resuelve la página
 * (onUploaded) y ya no se invita a enviarlo otra vez.
 */
function TransferStep({ booking, settings, onUploaded, onStateChanged, onRefresh, now }) {
  const { profile } = useAuth();
  const [uploading, setUploading] = useState(false);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState(null);
  const details = booking.transferDetails || (settings?.configured ? settings : null);
  const amount = booking.requestedPaymentAmount ?? booking.agreedDeposit;
  const left = remainingTime(booking.heldUntil, now);
  const reference = [profile?.firstName, profile?.lastName].filter(Boolean).join(' ');

  async function upload(file) {
    setUploading(true);
    setError(null);
    let receipt;
    try {
      receipt = await uploadTransferProof(booking.bookingId, file);
    } catch (cause) {
      const failure = classifyUploadError(cause);
      setError(failure);
      // La reserva cambió (venció o ya tiene comprobante): se muestra su estado real.
      if (failure.kind === 'state') onStateChanged();
      return false;
    } finally {
      setUploading(false);
    }
    await onUploaded(receipt);
    return true;
  }

  /** Tras un corte de conexión: ver si el comprobante llegó antes de volver a enviarlo. */
  async function refresh() {
    setRefreshing(true);
    try {
      await onRefresh();
      setError(null);
    } catch {
      setError({ kind: 'unknown', message: 'Seguimos sin poder confirmarlo. Probá actualizar de nuevo en unos segundos.' });
    } finally {
      setRefreshing(false);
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
        <ProofUpload onSubmit={upload} uploading={uploading || refreshing} />
        {error && <div className="notice notice--error" role="alert">
          <p>{error.message}</p>
          {error.kind === 'unknown' && <Button variant="secondary" onClick={refresh} disabled={refreshing}>
            {refreshing ? 'Actualizando…' : 'Actualizar estado'}</Button>}
        </div>}
      </> : <p className="notice">Los datos bancarios todavía no están disponibles. Escribile a la estética.</p>}
    </section>
  );
}

/**
 * Cambiar o cancelar el turno (CU14, CU15). Con 24 horas o más: reprogramar (una sola vez) y cancelar,
 * con su confirmación. Con menos: el aviso para comunicarse con la estética (E2 de CU14, E1 de CU15).
 * Si el servidor rechaza la cancelación (409 o 422), su mensaje manda aunque el front haya mostrado el
 * botón, y se recarga la reserva para ver el estado real.
 */
function ManageBooking({ booking, now, onCancelled, onRejected }) {
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const { cancel, cancelLate, reschedule, rescheduleLate, rescheduleUsed } = availableActions(booking, now);

  async function confirm() {
    setBusy(true);
    setError('');
    try {
      const result = await cancelMyBooking(booking.bookingId);
      setConfirming(false);
      onCancelled(result);
    } catch (cause) {
      if (cause.status === 409 || cause.status === 422) {
        setConfirming(false);
        onRejected(cause.message);
      } else {
        setError(cause.message || 'No pudimos cancelar el turno. Intentá nuevamente.');
      }
    } finally {
      setBusy(false);
    }
  }

  if (cancelLate) {
    return <p className="notice notice--warning">
      Faltan menos de 24 horas para tu turno, así que ya no se puede {rescheduleLate
        ? 'cancelar ni reprogramar' : 'cancelar'} desde acá. Para cambiarlo, comunicate con la estética.
    </p>;
  }
  if (!cancel && !reschedule) return null;
  // El plazo se muestra como fecha y hora concretas, no como una regla ("24 horas antes").
  const allowed = reschedule ? 'Podés reprogramarlo una vez o cancelarlo' : 'Podés cancelarlo';
  return <section className="client-manage" aria-labelledby="manage-title">
    <h2 id="manage-title" className="client-manage__title">¿Necesitás cambiar algo?</h2>
    <p className="client-deadline">
      <Icon name="clock" size={18} />
      <span>{allowed} hasta el <strong>{changeDeadlineLabel(booking.startsAt)}</strong>.
        {rescheduleUsed && ' Ya reprogramaste este turno una vez. Para otro cambio, comunicate con la estética.'}</span>
    </p>
    {/* Reprogramar se sugiere primero; cancelar queda como enlace para no competir con el cambio. */}
    <div className="client-manage__actions">
      {reschedule && <Button variant="secondary" to={`/mis-turnos/${booking.bookingId}/reprogramar`}>
        Reprogramar turno</Button>}
      {cancel && <button type="button" className="text-button text-button--danger"
        onClick={() => { setError(''); setConfirming(true); }}>Cancelar turno</button>}
    </div>
    {confirming && <CancelBookingDialog booking={booking} busy={busy} error={error}
      onConfirm={confirm} onClose={() => setConfirming(false)}
      rescheduleTo={reschedule ? `/mis-turnos/${booking.bookingId}/reprogramar` : null} />}
  </section>;
}

/** Aviso al volver de reprogramar: el resultado, o por qué el servidor no lo permitió. */
function rescheduleNotice(state) {
  if (state?.rescheduled) {
    return { ok: true, next: 'calendar', text: state.rescheduled.noticeQueued
      ? 'Listo, cambiamos tu turno. Ya le avisamos a la estética.' : 'Listo, cambiamos tu turno.' };
  }
  if (state?.rescheduleError) return { ok: false, text: state.rescheduleError };
  return null;
}

/** "Tu turno": estado en pasos, qué falta y hasta cuándo, y los datos del turno. */
export default function BookingDetailsPage() {
  const { bookingId } = useParams();
  const { state } = useLocation();
  const now = useNow();
  const loadBooking = useCallback((signal) => getMyBooking(bookingId, signal), [bookingId]);
  const { data: booking, error: loadError, setData: setBooking } = useApi(loadBooking);
  // Lo que pasó con la última acción: cancelar acá o reprogramar en su página (llega por el estado de la ruta).
  const [cancelNotice, setCancelNotice] = useState(() => rescheduleNotice(state));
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

  // Comprobante recibido pero sin poder recargar la reserva: se avisa que llegó y se ofrece actualizar.
  const [proofStale, setProofStale] = useState(null);

  async function proofUploaded(receipt) {
    try {
      await reload();
      setProofStale(null);
    } catch {
      // El POST ya confirmó la recepción: se toma su estado para no volver a pedir el comprobante.
      setBooking((current) => ({ ...current, status: receipt?.bookingStatus || 'PENDING_TRANSFER_VALIDATION' }));
      setProofStale({ refreshing: false, failedAgain: false });
    }
  }

  async function refreshAfterProof() {
    setProofStale((current) => current && { ...current, refreshing: true });
    try {
      await reload();
      setProofStale(null);
    } catch {
      setProofStale({ refreshing: false, failedAgain: true });
    }
  }

  async function reloadQuietly() {
    try { await reload(); } catch { /* Se mantiene la reserva que ya se veía. */ }
  }

  function cancelled(result) {
    setBooking(result.booking);
    setCancelNotice({ ok: true, next: 'rebook', text: result.noticeQueued
      ? 'Cancelaste el turno. Ya le avisamos a la estética.' : 'Cancelaste el turno.' });
  }

  async function cancelRejected(message) {
    setCancelNotice({ ok: false, text: message });
    try { await reload(); } catch { /* Se mantiene la reserva que ya se veía. */ }
  }

  const whatsapp = booking && whatsappLink(`Hola, te escribo por mi reserva ${bookingReference(booking.bookingId)} `
    + `de ${booking.serviceName}.`);
  const pending = booking?.status === 'PENDING_PAYMENT';
  const [, statusDescription] = booking ? bookingStatusInfo(booking) : [];

  const canAddToCalendar = booking && booking.status !== 'EXPIRED' && booking.status !== 'CASH_REJECTED' && !booking.status.startsWith('CANCELLED');
  const confirmed = booking?.status === 'CONFIRMED';
  const hasPaymentStep = pending
    && (booking.paymentMethod === 'MERCADO_PAGO' || booking.paymentMethod === 'BANK_TRANSFER');

  return <section className={`container page-section client-page${hasPaymentStep ? ' client-page--wide' : ''}`}>
    <Link className="back-link" to="/mis-turnos"><Icon name="chevronLeft" size={16} />Mis turnos</Link>
    {error && <div className="notice notice--error" role="alert">{error}</div>}
    {!error && !booking && <p role="status">Cargando reserva…</p>}
    {booking && <>
      {cancelNotice && <div className={`notice ${cancelNotice.ok ? 'notice--success' : 'notice--error'}`}
        role={cancelNotice.ok ? 'status' : 'alert'}>
        <p>{cancelNotice.text}</p>
        {/* Cada aviso ofrece el paso siguiente: volver a reservar, o actualizar el calendario con la nueva hora. */}
        {cancelNotice.next === 'rebook' && booking.serviceId && <div className="notice__actions">
          <Button to={`/tratamientos/${booking.serviceId}`}>Reservar otro horario</Button>
          <Button variant="ghost" to="/mis-turnos">Ir a mis turnos</Button>
        </div>}
        {cancelNotice.next === 'calendar' && <div className="notice__actions">
          <Button variant="secondary" onClick={() => downloadBookingCalendar(booking)}>
            <Icon name="calendarPlus" size={18} />Actualizar en mi calendario</Button>
        </div>}
      </div>}
      {proofStale && <div className="notice notice--success" role="status">
        <p>Recibimos tu comprobante. No pudimos actualizar el resto de la reserva{proofStale.failedAgain
          ? ' y seguimos sin poder hacerlo. Probá de nuevo en unos segundos.' : '.'} No hace falta enviarlo otra vez.</p>
        <Button variant="secondary" onClick={refreshAfterProof} disabled={proofStale.refreshing}>
          {proofStale.refreshing ? 'Actualizando…' : 'Actualizar estado'}</Button>
      </div>}
      {state?.justBooked && !cancelNotice && <p className="notice notice--success" role="status">
        Listo, te guardamos el horario. {pending ? 'Falta un paso para confirmarlo.' : 'Te avisamos cuando quede confirmado.'}
      </p>}
      {/* En la PC el paso de pago va a la derecha; en el celular queda debajo del estado. */}
      <div className={hasPaymentStep ? 'detail-grid' : 'detail-stack'}>
        <header className="detail-header">
          <h1>{booking.serviceName}</h1>
          <p className="detail-header__when">{longAppointment(booking.startsAt)}</p>
          <p className="detail-header__meta">con {booking.professionalName}</p>
        </header>

        {/* Con el turno ya confirmado, la barra de pasos no aporta: alcanza con el estado. */}
        {!confirmed && <BookingProgress steps={bookingSteps(booking)} />}
        <div className="status-panel" role="status">
          <StatusChip booking={booking} />
          <p>{statusDescription}</p>
        </div>

        {booking.paymentMethod === 'MERCADO_PAGO'
          && <OnlinePaymentPanel booking={booking} initialError={state?.checkoutError} now={now} onUpdated={reload} />}
        {pending && booking.paymentMethod === 'BANK_TRANSFER'
          && <TransferStep booking={booking} settings={settings} onUploaded={proofUploaded}
            onStateChanged={reloadQuietly} onRefresh={reload} now={now} />}

        <section className="client-payment-summary" aria-label="Resumen del pago">
          {/* Si el recuadro de pago ya dice cuánto pagar, el resumen solo agrega el resto. */}
          {paymentSummary(booking, formatMoneyShort).slice(hasPaymentStep ? 1 : 0)
            .map((line) => <p key={line}>{line}</p>)}
          <p className="fine-print">Reserva <span className="mono">{bookingReference(booking.bookingId)}</span></p>
        </section>

        {/* Turno confirmado: la acción principal es agendarlo. Si falta pagar, la principal es el pago. */}
        {confirmed && canAddToCalendar && <div className="client-primary-actions">
          {opensCalendarFiles()
            ? <Button onClick={() => downloadBookingCalendar(booking)}>
              <Icon name="calendarPlus" size={18} />Agregar al calendario</Button>
            : <>
              <Button href={googleCalendarUrl(booking)} target="_blank" rel="noreferrer">
                <Icon name="calendarPlus" size={18} />Agregar a Google Calendar</Button>
              <button type="button" className="text-button text-button--quiet"
                onClick={() => downloadBookingCalendar(booking)}>Otro calendario (.ics)</button>
            </>}
          {whatsapp && <Button variant="secondary" href={whatsapp} target="_blank" rel="noreferrer">
            <Icon name="chat" size={18} />Escribir por WhatsApp</Button>}
        </div>}

        <ManageBooking booking={booking} now={now}
          onCancelled={cancelled} onRejected={cancelRejected} />

        {!confirmed && <div className="detail-links">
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
        </div>}

        {/* Debajo de los calendarios: los comprobantes enviados, solo para ver o descargar. */}
        {booking.transferProofs?.length > 0 && <TransferProofsPanel proofs={booking.transferProofs} />}
      </div>
    </>}
  </section>;
}
