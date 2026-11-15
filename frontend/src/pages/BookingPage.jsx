import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { getBankTransferSettings, getBookingPreview, requestBooking, startMercadoPagoCheckout } from '../api/bookingsApi.js';
import { redirectToMercadoPago } from '../api/mercadoPagoRedirect.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { buildPaymentOptions, defaultPaymentOption, PAYMENT_METHODS } from '../booking/paymentOptions.js';
import { longAppointment } from '../utils/businessDate.js';
import { formatMoneyShort } from '../utils/money.js';
import Button from '../components/ui/Button.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import PageHeading from '../components/ui/PageHeading.jsx';
import PaymentOptionList from '../components/client/PaymentOptionList.jsx';
import StickyActionBar from '../components/client/StickyActionBar.jsx';

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const LOCAL_TIME_PATTERN = /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2})?$/;
const { MERCADO_PAGO, BANK_TRANSFER } = PAYMENT_METHODS;

function nextStepNote(method) {
  if (method === MERCADO_PAGO) {
    return 'Al reservar te llevamos a Mercado Pago. El turno se confirma cuando se acredita el pago.';
  }
  if (method === BANK_TRANSFER) {
    return 'Al reservar te guardamos el horario para que transfieras y subas el comprobante. En el paso siguiente ves los datos y el plazo.';
  }
  return 'La estética revisa la solicitud y el turno queda confirmado cuando la aprueba.';
}

function submitErrorMessage(error) {
  if (error.status === 401) return 'Tu sesión venció. Ingresá nuevamente para reservar el turno.';
  if (error.code === 'BANK_TRANSFER_UNAVAILABLE') return 'La transferencia dejó de estar disponible. Elegí otra forma de pago.';
  if (error.status === 409 && error.code === 'IDEMPOTENCY_KEY_REUSED') {
    return 'La solicitud cambió. Volvé a elegir el turno antes de intentarlo.';
  }
  return 'No pudimos enviar la reserva. Podés reintentar sin duplicar el turno.';
}

/** Paso 2 de la reserva: revisar el turno, elegir cómo pagar y reservar. */
export default function BookingPage() {
  const [params] = useSearchParams();
  const location = useLocation();
  const navigate = useNavigate();
  const { isAuthenticated, endSession } = useAuth();
  const professionalServiceId = params.get('professionalServiceId');
  const startsAt = params.get('startsAt');
  const selected = UUID_PATTERN.test(professionalServiceId || '') && LOCAL_TIME_PATTERN.test(startsAt || '');
  const [preview, setPreview] = useState(null);
  const [previewError, setPreviewError] = useState('');
  const [loadingPreview, setLoadingPreview] = useState(false);
  const [previewAttempt, setPreviewAttempt] = useState(0);
  const [optionId, setOptionId] = useState('');
  const [bankSettings, setBankSettings] = useState(null);
  const [bankError, setBankError] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [submitError, setSubmitError] = useState('');
  const requestKey = useRef(null);
  const signInUrl = '/ingresar?returnTo=' + encodeURIComponent(location.pathname + location.search);

  useEffect(() => {
    requestKey.current = null;
    setSubmitError('');
    setPreview(null);
    setPreviewError('');
    if (!selected) return undefined;
    const controller = new AbortController();
    setLoadingPreview(true);
    getBookingPreview(professionalServiceId, startsAt, controller.signal)
      .then((data) => {
        if (controller.signal.aborted) return;
        setPreview(data);
        setOptionId(defaultPaymentOption(buildPaymentOptions(data), data)?.id || '');
      })
      .catch((error) => {
        if (controller.signal.aborted) return;
        setPreviewError(error.status === 409 || error.status === 404
          ? 'El horario seleccionado ya no está disponible. Elegí otro horario.'
          : 'No pudimos consultar el turno. Intentá de nuevo.');
      })
      .finally(() => { if (!controller.signal.aborted) setLoadingPreview(false); });
    return () => controller.abort();
  }, [selected, professionalServiceId, startsAt, previewAttempt]);

  const options = useMemo(() => buildPaymentOptions(preview), [preview]);
  const offersTransfer = options.some((option) => option.method === BANK_TRANSFER);

  useEffect(() => {
    if (!offersTransfer || !isAuthenticated) return undefined;
    const controller = new AbortController();
    setBankSettings(null);
    setBankError(false);
    getBankTransferSettings(controller.signal).then(setBankSettings).catch(() => {
      if (!controller.signal.aborted) setBankError(true);
    });
    return () => controller.abort();
  }, [offersTransfer, isAuthenticated]);

  const transferReason = bankError ? 'No pudimos consultar los datos bancarios. Elegí otra forma de pago o reintentá más tarde.'
    : bankSettings && !bankSettings.configured ? 'La estética todavía no cargó sus datos bancarios.' : '';
  const unavailable = Object.fromEntries(options
    .filter((option) => option.method === BANK_TRANSFER && transferReason)
    .map((option) => [option.id, transferReason]));
  const usable = options.filter((option) => !unavailable[option.id]);
  const option = usable.find((item) => item.id === optionId) || usable[0] || null;
  const waitingBank = option?.method === BANK_TRANSFER && !bankSettings?.configured;
  const canSubmit = isAuthenticated && option && !waitingBank && !submitting;

  function chooseOption(id) {
    setOptionId(id);
    setSubmitError('');
    requestKey.current = null;
  }

  async function submit(event) {
    event.preventDefault();
    if (!canSubmit || !preview) return;
    setSubmitting(true);
    setSubmitError('');
    let booking;
    try {
      requestKey.current ||= crypto.randomUUID();
      booking = await requestBooking({ professionalServiceId, startsAt }, option.method,
        requestKey.current, option.choice, preview.paymentConditions?.version);
    } catch (error) {
      setSubmitting(false);
      if (error.status === 409 && error.code === 'SLOT_UNAVAILABLE') {
        setPreview(null);
        setPreviewError('Ese horario acaba de ocuparse. Elegí otro horario.');
        return;
      }
      if (error.code === 'PAYMENT_CONDITIONS_CHANGED' || error.code === 'PAYMENT_METHOD_UNAVAILABLE') {
        requestKey.current = null;
        setPreviewAttempt((value) => value + 1);
        setSubmitError('Las condiciones de pago cambiaron. Revisá las opciones actualizadas antes de reservar.');
        return;
      }
      if (error.status === 401) endSession();
      if (error.code === 'BANK_TRANSFER_UNAVAILABLE') setBankSettings({ configured: false });
      setSubmitError(submitErrorMessage(error));
      return;
    }

    const detail = '/mis-turnos/' + booking.bookingId;
    if (booking.paymentMethod !== MERCADO_PAGO) {
      navigate(detail, { replace: true, state: { justBooked: true } });
      return;
    }
    try {
      const checkout = await startMercadoPagoCheckout(booking.bookingId);
      redirectToMercadoPago(checkout.checkoutUrl);
    } catch (error) {
      if (error.status === 401) endSession();
      // La reserva ya existe: el detalle permite reintentar el pago sin duplicarla.
      navigate(detail, { replace: true, state: { justBooked: true,
        checkoutError: error.message || 'No pudimos abrir Mercado Pago. Probá de nuevo desde acá.' } });
    }
  }

  if (!selected) {
    return <section className="container page-section client-page">
      <PageHeading title="Solicitar una reserva" description="Primero elegí un tratamiento y un horario." />
      <EmptyState title="Elegí un tratamiento y un horario">
        <p>Desde la lista de tratamientos elegís el día y la hora que te queden mejor.</p>
        <Button to="/tratamientos">Ver tratamientos</Button>
      </EmptyState>
    </section>;
  }

  return (
    <section className="container page-section client-page client-page--wide">
      <PageHeading title="Confirmá tu turno" description="Revisá los datos y elegí cómo pagar." />
      {loadingPreview && <p role="status">Consultando el horario…</p>}
      {previewError && <div className="notice notice--error" role="alert">
        <p>{previewError}</p>
        <div className="notice__actions">
          {previewError.startsWith('No pudimos') && <Button variant="secondary"
            onClick={() => setPreviewAttempt((value) => value + 1)}>Volver a intentar</Button>}
          <Button to="/tratamientos" variant="secondary">Ver otros tratamientos</Button>
        </div>
      </div>}

      {preview && <form className="booking-confirm split-layout" onSubmit={submit}>
        <section className="summary-card split-layout__aside" aria-labelledby="summary-title">
          <h2 id="summary-title" className="visually-hidden">Resumen del turno</h2>
          <p className="summary-card__service">{preview.serviceName}</p>
          <p className="summary-card__when">{longAppointment(preview.startsAt)}</p>
          <p className="summary-card__meta">con {preview.professionalName} · {preview.durationMinutes} minutos
            · {formatMoneyShort(preview.price)}</p>
          {location.key !== 'default' && <button type="button" className="text-button"
            onClick={() => navigate(-1)}>Cambiar horario</button>}
        </section>

        <div className="split-layout__main">
          {options.length > 0 ? (
            <PaymentOptionList options={options} value={option?.id} onChange={chooseOption}
              unavailable={unavailable} disabled={submitting || !isAuthenticated} />
          ) : (
            <p className="notice notice--warning" role="alert">Este turno no tiene formas de pago disponibles en este momento. Escribile a la estética para reservarlo.</p>
          )}
          {option && <p className="fine-print">{nextStepNote(option.method)}</p>}

          {submitError && <div className="notice notice--error" role="alert">
            <p>{submitError}</p>
            {submitError.includes('sesión') && <Link to={signInUrl}>Ingresar nuevamente</Link>}
          </div>}

          <StickyActionBar label="Total de la reserva"
            title={option ? (option.dueNow > 0 ? `${formatMoneyShort(option.dueNow)} ahora` : 'Sin pago previo') : ''}
            detail={option && (option.dueLater > 0
              ? `${formatMoneyShort(option.dueLater)} el día del turno` : 'Nada más el día del turno')}>
            {isAuthenticated ? (
              <button className="button button--primary" type="submit" disabled={!canSubmit}>
                {submitting ? 'Reservando…' : option?.method === MERCADO_PAGO ? 'Reservar y pagar' : 'Reservar turno'}
              </button>
            ) : (
              <Button to={signInUrl}>Ingresar para reservar</Button>
            )}
          </StickyActionBar>
        </div>
      </form>}
    </section>
  );
}
