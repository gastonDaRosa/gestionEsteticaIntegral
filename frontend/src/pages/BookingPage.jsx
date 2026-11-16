import { useEffect, useRef, useState } from 'react';
import { Link, useLocation, useSearchParams } from 'react-router-dom';
import { getBankTransferSettings, getBookingPreview, requestBooking, startMercadoPagoCheckout } from '../api/bookingsApi.js';
import { redirectToMercadoPago } from '../api/mercadoPagoRedirect.js';
import BookingStatus from '../components/BookingStatus.jsx';
import { useAuth } from '../auth/AuthContext.jsx';
import Button from '../components/ui/Button.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import PageHeading from '../components/ui/PageHeading.jsx';
import '../styles/booking.css';

const METHODS = [
  { value: 'MERCADO_PAGO', label: 'Mercado Pago', pending: 'Pago en línea del importe elegido' },
  { value: 'BANK_TRANSFER', label: 'Transferencia bancaria', pending: 'Pendiente de comprobante' },
  { value: 'CASH', label: 'Efectivo al asistir', pending: 'Pendiente de aprobación' },
  { value: 'NO_UPFRONT', label: 'Pagar al asistir — requiere aprobación de Leniza', pending: 'Sin anticipo; la solicitud requiere aprobación' },
];
function methodsFor(preview, choice) {
  const terms = preview?.paymentConditions;
  const amount = Number(choice === 'FULL' ? preview?.price : preview?.deposit);
  return METHODS.filter(({ value }) => {
    if (value === 'CASH') return false;
    if (value === 'NO_UPFRONT') return amount === 0
      && (Number(preview?.price) === 0 || terms?.cashEnabled === true);
    if (amount <= 0) return false;
    return value === 'MERCADO_PAGO'
      ? terms?.mercadoPagoEnabled === true && terms?.mercadoPagoAvailable === true
      : terms?.transferEnabled === true && terms?.transferAvailable === true;
  });
}
const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const LOCAL_TIME_PATTERN = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2})?$/;

function appointmentTime(value) {
  if (!value) return '';
  const [date, time] = value.split('T');
  const [year, month, day] = date.split('-').map(Number);
  const dayLabel = new Intl.DateTimeFormat('es-UY', {
    weekday: 'long', day: 'numeric', month: 'long', year: 'numeric',
  }).format(new Date(year, month - 1, day, 12));
  return dayLabel + ' a las ' + time.slice(0, 5);
}

function money(value) {
  return new Intl.NumberFormat('es-UY', { style: 'currency', currency: 'UYU' })
    .format(Number(value));
}

function nextStep(method) {
  if (method === 'NO_UPFRONT') return 'No tenés que pagar un anticipo. La administradora debe aprobar la solicitud.';
  if (method === 'CASH') {
    return 'La estética debe aprobar la solicitud. Si la aprueba, pagarás al asistir.';
  }
  if (method === 'BANK_TRANSFER') {
    return 'Debés presentar el comprobante para que la estética verifique la transferencia.';
  }
  return 'Debés completar el pago en línea para que la reserva pueda confirmarse.';
}

export default function BookingPage() {
  const [params] = useSearchParams();
  const location = useLocation();
  const { isAuthenticated, endSession } = useAuth();
  const professionalServiceId = params.get('professionalServiceId');
  const startsAt = params.get('startsAt');
  const selected = UUID_PATTERN.test(professionalServiceId || '')
    && LOCAL_TIME_PATTERN.test(startsAt || '');
  const [preview, setPreview] = useState(null);
  const [previewError, setPreviewError] = useState('');
  const [loadingPreview, setLoadingPreview] = useState(false);
  const [previewAttempt, setPreviewAttempt] = useState(0);
  const [paymentMethod, setPaymentMethod] = useState('CASH');
  const [paymentChoice, setPaymentChoice] = useState('DEPOSIT');
  const [bankSettings, setBankSettings] = useState(null);
  const [bankAccountId, setBankAccountId] = useState('MAIN');
  const [bankError, setBankError] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [openingCheckout, setOpeningCheckout] = useState(false);
  const [checkoutError, setCheckoutError] = useState('');
  const [booking, setBooking] = useState(null);
  const [submitError, setSubmitError] = useState('');
  const requestKey = useRef(null);
  const returnTo = location.pathname + location.search;
  const signInUrl = '/ingresar?returnTo=' + encodeURIComponent(returnTo);

  useEffect(() => {
    requestKey.current = null;
    setBooking(null);
    setSubmitError('');
    setCheckoutError('');
    setPreview(null);
    setPreviewError('');
    if (!selected) return undefined;
    const controller = new AbortController();
    setLoadingPreview(true);
    getBookingPreview(professionalServiceId, startsAt, controller.signal)
      .then((data) => {
        if (controller.signal.aborted) return;
        setPreview(data);
        const terms = data.paymentConditions;
        const choice = terms?.paymentMode === 'FULL_PAYMENT' ? 'FULL' : 'DEPOSIT';
        setPaymentChoice(choice);
        setPaymentMethod(methodsFor(data, choice)[0]?.value || '');
        setBankAccountId(terms?.accounts?.[0]?.id || 'MAIN');
      })
      .catch((error) => {
        if (controller.signal.aborted) return;
        setPreviewError(error.status === 409 || error.status === 404
          ? 'El horario seleccionado ya no está disponible. Elegí otro horario.'
          : 'No pudimos consultar el turno. Intentá de nuevo.');
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoadingPreview(false);
      });
    return () => controller.abort();
  }, [selected, professionalServiceId, startsAt, previewAttempt]);

  useEffect(() => {
    if (paymentMethod !== 'BANK_TRANSFER' || !isAuthenticated) return undefined;
    if (preview?.paymentConditions?.accounts) {
      setBankSettings(preview.paymentConditions.accounts.find((account) => account.id === bankAccountId) || null);
      setBankError('');
      return undefined;
    }
    const controller = new AbortController();
    setBankSettings(null);
    setBankError('');
    getBankTransferSettings(controller.signal).then(setBankSettings).catch(() => {
      if (!controller.signal.aborted) setBankError('No pudimos consultar los datos de transferencia.');
    });
    return () => controller.abort();
  }, [paymentMethod, isAuthenticated, preview, bankAccountId]);

  function chooseMethod(value) {
    setPaymentMethod(value);
    setSubmitError('');
    requestKey.current = null;
  }

  async function openCheckout(bookingId) {
    if (openingCheckout) return;
    setOpeningCheckout(true);
    setCheckoutError('');
    try {
      const checkout = await startMercadoPagoCheckout(bookingId);
      redirectToMercadoPago(checkout.checkoutUrl);
    } catch (error) {
      if (error.status === 401) endSession();
      setCheckoutError(error.code === 'BOOKING_HOLD_EXPIRED'
        ? 'Venció el plazo de esta reserva. Elegí un nuevo horario.'
        : error.message || 'No pudimos abrir Mercado Pago. Podés reintentar sin crear otra reserva.');
    } finally {
      setOpeningCheckout(false);
    }
  }

  async function submit(event) {
    event.preventDefault();
    if (!preview || !isAuthenticated || submitting || booking
        || !validMethod || (paymentMethod === 'BANK_TRANSFER' && !bankSettings?.configured)) return;
    setSubmitting(true);
    setSubmitError('');
    try {
      requestKey.current ||= crypto.randomUUID();
      const result = await requestBooking({ professionalServiceId, startsAt },
        paymentMethod, requestKey.current, paymentChoice, preview.paymentConditions?.version,
        preview.paymentConditions?.settingsVersion, paymentMethod === 'BANK_TRANSFER' ? bankAccountId : undefined);
      setBooking(result);
      if (paymentMethod === 'MERCADO_PAGO') await openCheckout(result.bookingId);
    } catch (error) {
      if (error.status === 409 && error.code === 'SLOT_UNAVAILABLE') {
        setPreview(null);
        setPreviewError('Ese horario acaba de ocuparse. Elegí otro horario.');
      } else if (error.code === 'PAYMENT_CONDITIONS_CHANGED' || error.code === 'PAYMENT_METHOD_UNAVAILABLE') {
        requestKey.current = null;
        setPreviewAttempt((value) => value + 1);
        setSubmitError('Las condiciones de pago cambiaron. Revisá los datos actualizados antes de volver a solicitar.');
      } else if (error.status === 401) {
        endSession();
        setSubmitError('Tu sesión venció. Ingresá nuevamente para solicitar el turno.');
      } else if (error.code === 'BANK_TRANSFER_UNAVAILABLE') {
        setBankSettings(null);
        setSubmitError('La transferencia dejó de estar disponible. Elegí otro medio de pago.');
      } else {
        setSubmitError(error.status === 409 && error.code === 'IDEMPOTENCY_KEY_REUSED'
          ? 'La solicitud cambió. Volvé a elegir el turno antes de intentarlo.'
          : 'No pudimos enviar la solicitud. Podés reintentar sin duplicar el turno.');
      }
    } finally {
      setSubmitting(false);
    }
  }

  const terms = preview?.paymentConditions;
  const amount = paymentChoice === 'FULL' ? Number(preview?.price) : Number(preview?.deposit);
  const availableMethods = methodsFor(preview, paymentChoice);
  const validMethod = availableMethods.some((method) => method.value === paymentMethod);

  function choosePaymentChoice(value) {
    setPaymentChoice(value); requestKey.current = null; setSubmitError('');
    setPaymentMethod(methodsFor(preview, value)[0]?.value || '');
  }

  return (
    <section className="container page-section booking-page">
      <PageHeading title="Solicitar una reserva"
        description="Revisá los datos del turno antes de enviar la solicitud." />
      {!selected && (
        <EmptyState title="Elegí un tratamiento y un horario">
          <p>Para solicitar una reserva, primero seleccioná un horario disponible.</p>
          <Button to="/tratamientos">Ver tratamientos</Button>
        </EmptyState>
      )}
      {selected && loadingPreview && <p role="status">Consultando el horario…</p>}
      {selected && previewError && (
        <div className="booking-alert" role="alert">
          <p>{previewError}</p>
          {previewError.startsWith('No pudimos') &&
            <Button variant="secondary" onClick={() => setPreviewAttempt((current) => current + 1)}>
              Volver a intentar
            </Button>}
          <Button to="/tratamientos" variant="secondary">Ver otros tratamientos</Button>
        </div>
      )}
      {selected && preview && !booking && (
        <div className="booking-content">
          <div className="booking-summary">
            <h2>Resumen del turno</h2>
            <dl>
              <div><dt>Tratamiento</dt><dd>{preview.serviceName}</dd></div>
              <div><dt>Profesional</dt><dd>{preview.professionalName}</dd></div>
              <div><dt>Fecha y hora</dt><dd>{appointmentTime(preview.startsAt)}</dd></div>
              <div><dt>Duración</dt><dd>{preview.durationMinutes} minutos</dd></div>
              <div><dt>Precio actual</dt><dd>{money(preview.price)}</dd></div>
              <div><dt>Seña prevista</dt><dd>{money(preview.deposit)}</dd></div>
            </dl>
            <p className="booking-note">El precio y la seña definitivos se guardan al solicitar.
              El turno queda pendiente hasta que se cumpla la condición del medio elegido.</p>
          </div>
          <form className="booking-form" onSubmit={submit}>
            <fieldset disabled={submitting || !isAuthenticated}>
              <legend>Importe a pagar</legend>
              {terms?.paymentMode !== 'FULL_PAYMENT' && <label className="booking-method">
                <input type="radio" name="paymentChoice" checked={paymentChoice === 'DEPOSIT'} onChange={() => choosePaymentChoice('DEPOSIT')} />
                {Number(preview.deposit) === 0 ? 'Sin anticipo' : 'Pagar seña'}: {money(preview.deposit)}
              </label>}
              <label className="booking-method"><input type="radio" name="paymentChoice" checked={paymentChoice === 'FULL'} onChange={() => choosePaymentChoice('FULL')} />
                Pagar total: {money(preview.price)}</label>
            </fieldset>
            <fieldset disabled={submitting || !isAuthenticated}>
              <legend>¿Cómo querés pagar?</legend>
              {availableMethods.map((method) => (
                <label className="booking-method" key={method.value}>
                  <input type="radio" name="paymentMethod" value={method.value}
                    checked={paymentMethod === method.value}
                    onChange={() => chooseMethod(method.value)} />
                  <span><strong>{method.value === 'NO_UPFRONT' && Number(preview.price) === 0
                    ? 'Reservar sin anticipo — requiere aprobación de Leniza' : method.label}</strong><small>{method.pending}</small></span>
                </label>
              ))}
            </fieldset>
            {paymentMethod === 'BANK_TRANSFER' && <div className="booking-bank-details">
              <h2>Datos para transferir</h2>
              {terms?.accounts?.length > 1 && <label>Cuenta para transferir
                <select value={bankAccountId} onChange={(event) => {
                  setBankAccountId(event.target.value); requestKey.current = null;
                }}>
                  {terms.accounts.map((account) => <option key={account.id} value={account.id}>
                    {account.bankName} — {account.accountNumber}
                  </option>)}
                </select>
              </label>}
              {bankError && <p role="alert">{bankError}</p>}
              {!bankSettings && !bankError && <p>Consultando datos bancarios…</p>}
              {bankSettings && !bankSettings.configured && <p>La estética aún no configuró los datos bancarios. Esta opción no está disponible.</p>}
              {bankSettings?.configured && <dl>
                <div><dt>Banco</dt><dd>{bankSettings.bankName}</dd></div>
                <div><dt>Titular</dt><dd>{bankSettings.accountHolder}</dd></div>
                <div><dt>Tipo de cuenta</dt><dd>{bankSettings.accountType}</dd></div>
                <div><dt>Número de cuenta</dt><dd>{bankSettings.accountNumber}</dd></div>
                <div><dt>Moneda</dt><dd>{bankSettings.currency}</dd></div>
              </dl>}
              {bankSettings?.instructions && <p>{bankSettings.instructions}</p>}
              {bankSettings?.configured && <p>Después de solicitar el turno, podrás subir el comprobante en el detalle de la reserva.</p>}
            </div>}
            {!availableMethods.length && <p role="alert">No hay medios disponibles para esta opción. Elegí otra opción o contactá a la estética.</p>}
            {amount > 0 && amount < Number(preview.price) && <p className="booking-note">
              Pagás ahora {money(amount)}. El saldo de {money(Number(preview.price) - amount)} se paga a Leniza al asistir, fuera de este flujo de reserva.
            </p>}
            <p className="booking-note">Plazos: {terms?.paymentHoldHours ?? 12} horas para pagar o presentar el comprobante; {terms?.approvalHoldHours ?? 24} horas para aprobar solicitudes sin anticipo, sin superar el inicio del turno.</p>
            <p className="booking-note">Enviar la solicitud retiene temporalmente el horario;
              {paymentMethod === 'MERCADO_PAGO'
                ? ' después pasarás al pago del importe elegido en Mercado Pago. El turno se confirma al verificar el cobro.'
                : ' no confirma el turno ni realiza un cobro. Verás el plazo al finalizar.'}</p>
            {!isAuthenticated ? (
              <div className="booking-actions">
                <p>Ingresá para enviar la solicitud de este turno.</p>
                <Button to={signInUrl}>Ingresar para reservar</Button>
              </div>
            ) : (
              <button className="button button--primary" type="submit" disabled={submitting
                || !validMethod
                || (paymentMethod === 'BANK_TRANSFER' && !bankSettings?.configured)}>
                {submitting ? 'Preparando reserva…'
                  : paymentMethod === 'MERCADO_PAGO' ? 'Continuar a Mercado Pago' : 'Solicitar este turno'}
              </button>
            )}
            {submitError && (
              <div role="alert" className="booking-alert">
                <p>{submitError}</p>
                {submitError.includes('sesión') && <Link to={signInUrl}>Ingresar nuevamente</Link>}
              </div>
            )}
          </form>
        </div>
      )}
      {booking && (
        <div className="booking-success" role="status">
          <h2>Solicitud recibida</h2>
          <BookingStatus booking={booking} />
          <p>Tu turno con {preview?.professionalName} para {preview?.serviceName} quedó
            pendiente. Todavía no está confirmado.</p>
          <dl>
            <div><dt>Número de reserva</dt><dd>{booking.bookingId}</dd></div>
            <div><dt>Horario</dt><dd>{appointmentTime(booking.startsAt)}</dd></div>
            <div><dt>Precio acordado</dt><dd>{money(booking.agreedPrice)}</dd></div>
            <div><dt>Seña acordada</dt><dd>{money(booking.agreedDeposit)}</dd></div>
            <div><dt>Importe elegido</dt><dd>{money(booking.requestedPaymentAmount ?? booking.agreedDeposit)}</dd></div>
            <div><dt>Horario retenido hasta</dt><dd>{appointmentTime(booking.heldUntil)}</dd></div>
          </dl>
          <p>{nextStep(booking.paymentMethod)}</p>
          {booking.paymentMethod === 'MERCADO_PAGO' && <>
            <p>Mercado Pago cobrará el importe elegido: {money(booking.requestedPaymentAmount ?? booking.agreedPrice)}.</p>
            {checkoutError && <p className="booking-alert" role="alert">{checkoutError}</p>}
            <button className="button button--primary" type="button"
              disabled={openingCheckout} onClick={() => openCheckout(booking.bookingId)}>
              {openingCheckout ? 'Abriendo Mercado Pago…' : 'Ir a pagar con Mercado Pago'}
            </button>
          </>}
          <Link className="button button--primary" to={'/mis-turnos/' + booking.bookingId}>
            Ver detalle de la reserva
          </Link>
        </div>
      )}
    </section>
  );
}
