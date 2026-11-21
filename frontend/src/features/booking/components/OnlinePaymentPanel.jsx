import { useCallback, useEffect, useState } from 'react';
import { getOnlinePaymentAttempts, startMercadoPagoCheckout } from '../../../api/bookingsApi.js';
import { redirectToMercadoPago } from '../../../api/mercadoPagoRedirect.js';
import useApi from '../../../hooks/useApi.js';
import { formatMoney } from '../../../utils/money.js';
import { remainingTime } from '../../../utils/remainingTime.js';
import { isHoldExpired, bookingReference } from '../bookingState.js';

const LABELS = {
  PREPARING: 'Preparando el pago', CHECKOUT_READY: 'Listo para continuar en Mercado Pago',
  PROCESSING: 'Pago en procesamiento', OUTCOME_UNKNOWN: 'Resultado pendiente de verificar',
  TECHNICAL_ERROR: 'No se pudo iniciar el pago', APPROVED: 'Pago aprobado',
  REJECTED: 'Intento rechazado', CANCELLED: 'Intento cancelado',
};
const ACTIVE = new Set(['PREPARING', 'CHECKOUT_READY', 'PROCESSING', 'OUTCOME_UNKNOWN', 'TECHNICAL_ERROR']);

export default function OnlinePaymentPanel({ booking, initialError, now, onUpdated }) {
  const [opening, setOpening] = useState(false);
  const [error, setError] = useState(initialError || '');
  const request = useCallback((signal) => getOnlinePaymentAttempts(booking.bookingId, signal), [booking.bookingId]);
  const history = useApi(request, { keepData: true });
  const active = history.data?.attempts.find((attempt) => ACTIVE.has(attempt.status));
  const paid = booking.paymentStatus === 'APPROVED' || booking.paymentStatus === 'APPROVED_BUT_BLOCKED';
  const continuationPending = booking.paymentStatus === 'APPROVED' && booking.paymentContinuationStatus === 'PENDING';
  const activeId = active?.attemptId || (continuationPending ? 'continuation-' + booking.bookingId : null);
  const left = remainingTime(booking.heldUntil, now);
  const eligible = !paid && booking.status === 'PENDING_PAYMENT' && history.data?.canContinue && !isHoldExpired(booking, now);
  const unknown = active?.status === 'OUTCOME_UNKNOWN' || active?.status === 'TECHNICAL_ERROR';
  const action = active?.status === 'CHECKOUT_READY' ? 'Continuar en Mercado Pago'
    : unknown ? 'Recuperar intento de pago'
      : history.data?.attempts.length ? 'Volver a intentar el pago' : 'Pagar con Mercado Pago';

  const refreshHistory = history.reload;
  // Consultar el estado nunca crea un pago. Mantiene el polling tras el vencimiento para mostrar confirmaciones tardías.
  useEffect(() => {
    if (!activeId) return undefined;
    const timer = window.setInterval(() => {
      refreshHistory();
      onUpdated().catch(() => {});
    }, 5000);
    return () => window.clearInterval(timer);
  }, [activeId, onUpdated, refreshHistory]);

  async function refresh() {
    refreshHistory();
    try { await onUpdated(); } catch { setError('No pudimos actualizar la reserva. Intentá nuevamente.'); }
  }

  async function pay() {
    if (opening || !eligible) return;
    setOpening(true);
    setError('');
    try {
      const checkout = await startMercadoPagoCheckout(booking.bookingId);
      redirectToMercadoPago(checkout.checkoutUrl);
    } catch (cause) {
      setError(cause.message || 'No pudimos abrir Mercado Pago. El intento conserva su referencia.');
      await refresh();
    } finally { setOpening(false); }
  }

  return <section className="detail-card" aria-labelledby="online-title">
    <h2 id="online-title" className="detail-card__title">Pago en línea</h2>
    <p>{booking.serviceName} · Mercado Pago · {history.data?.currency || 'UYU'}</p>
    <p className="due-amount">{formatMoney(history.data?.amount ?? booking.requestedPaymentAmount)}</p>
    {!paid && left && booking.status === 'PENDING_PAYMENT' && <p className="deadline">Tenés {left} para completar el pago. Reintentar no extiende este plazo.</p>}
    {!paid && isHoldExpired(booking, now) && <p className="notice notice--warning">Venció el plazo para pagar esta reserva.</p>}
    <p className="fine-print">El turno se confirma al verificar el pago. Los importes corresponden a las condiciones acordadas al reservar.</p>
    {unknown && <p role="status">El resultado todavía es desconocido. Recuperar reutiliza el mismo intento; no inicia otro cobro.</p>}
    {active?.status === 'PROCESSING' && <p role="status">Existe un pago en procesamiento. Esperá su confirmación antes de iniciar otro.</p>}
    {history.loading && !history.data && <p role="status">Consultando intentos de pago…</p>}
    {history.error && <p role="alert">No pudimos consultar los intentos. Actualizá el estado antes de pagar.</p>}
    {eligible && !history.error && <button className="button button--primary button--block" type="button"
      onClick={pay} disabled={opening || history.loading}>
      {opening ? 'Abriendo Mercado Pago…' : action}
    </button>}
    <button className="text-button" type="button" onClick={refresh} disabled={history.loading}>Actualizar estado del pago</button>
    {error && <p role="alert" className="notice notice--error">{error}</p>}
    {history.data?.attempts.length > 0 && <details open={history.data.attempts.length === 1}>
      <summary>Ver intentos de pago ({history.data.attempts.length})</summary>
      <ol aria-label="Intentos de pago">{history.data.attempts.map((attempt) => <li key={attempt.attemptId}>
        <strong>{LABELS[attempt.status] || 'Estado pendiente'}</strong>
        {attempt.status === 'APPROVED' && <p>Este pago confirmó tu turno.</p>}
        <p>{formatMoney(attempt.amount)} {attempt.currency} · {attempt.concept}</p>
        <p>Referencia: {bookingReference(attempt.attemptId)} · <time dateTime={attempt.createdAt}>{new Date(attempt.createdAt).toLocaleString('es-UY')}</time></p>
        {attempt.detail && <p>{attempt.detail}</p>}
      </li>)}</ol>
    </details>}
  </section>;
}
