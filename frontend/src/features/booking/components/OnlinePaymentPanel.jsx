import { useCallback, useEffect, useState } from 'react';
import { getOnlinePaymentAttempts, startMercadoPagoCheckout } from '../../../api/bookingsApi.js';
import { redirectToMercadoPago } from '../../../api/mercadoPagoRedirect.js';
import useApi from '../../../hooks/useApi.js';
import { formatMoneyShort } from '../../../utils/money.js';
import { dateParts } from '../../../utils/dates.js';
import Icon from '../../../components/ui/Icon.jsx';
import { remainingTime } from '../../../utils/remainingTime.js';
import { isHoldExpired } from '../bookingState.js';

/** "lunes 7 jun, 10:00" para el vencimiento de la retención. */
function holdLabel(heldUntil) {
  const { weekdayLong, day, month } = dateParts(heldUntil);
  return `${weekdayLong} ${day} ${month}, ${heldUntil.slice(11, 16)}`;
}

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
  const processing = active?.status === 'PROCESSING';
  const amount = history.data?.amount ?? booking.requestedPaymentAmount;
  const isFull = Number(amount) >= Number(booking.agreedPrice);
  const action = active?.status === 'CHECKOUT_READY' ? 'Continuar en Mercado Pago'
    : unknown ? 'Revisar mi pago'
      : history.data?.attempts.length ? 'Volver a intentar el pago' : `Pagar ${formatMoneyShort(amount)} con Mercado Pago`;
  const expired = !paid && isHoldExpired(booking, now);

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
    } catch {
      setError('No pudimos abrir Mercado Pago. Actualizá el estado del pago e intentá nuevamente.');
      await refresh();
    } finally { setOpening(false); }
  }

  // Un solo mensaje por estado: qué pasa ahora y, si corresponde, un único botón.
  return <section className="detail-card" aria-labelledby="online-title">
    <h2 id="online-title" className="section-label">{isFull ? 'Pago para confirmar' : 'Seña para confirmar'}</h2>
    <p className="due-amount">{formatMoneyShort(amount)}</p>
    {!paid && !expired && left && booking.status === 'PENDING_PAYMENT' && <p className="client-deadline">
      <Icon name="clock" size={18} />
      <span>Te guardamos el horario hasta el <strong>{holdLabel(booking.heldUntil)}</strong> (quedan {left}).</span>
    </p>}
    {expired && <p className="notice notice--warning">Venció el plazo para pagar esta reserva.</p>}
    {paid && <p className="notice notice--success" role="status">{continuationPending
      ? 'Pago aprobado. Estamos confirmando tu turno.' : 'Pago aprobado.'}</p>}
    {processing && <p className="client-payment-state" role="status">
      <span className="client-state-chip">Procesando</span>
      Estamos esperando la confirmación de Mercado Pago. No hace falta que hagas nada.
    </p>}
    {unknown && <p className="client-payment-state" role="status">
      <span className="client-state-chip client-state-chip--warning">Sin respuesta</span>
      No sabemos si el pago se completó. Revisalo antes de intentar de nuevo: no se te va a cobrar dos veces.
    </p>}
    {history.loading && !history.data && <p role="status">Consultando el estado del pago…</p>}
    {history.error && <p role="alert" className="notice notice--error">No pudimos consultar el estado del pago. Actualizalo antes de pagar.</p>}
    {eligible && !history.error && <button className={`button ${unknown ? 'button--secondary' : 'button--primary'} button--block`}
      type="button" onClick={pay} disabled={opening || history.loading}>
      {opening ? 'Abriendo Mercado Pago…' : action}
    </button>}
    {!paid && !expired && <p className="fine-print">El turno se confirma cuando Mercado Pago aprueba el pago.</p>}
    {/* El estado se actualiza solo; el botón queda solo si falló la consulta o el pago está en curso. */}
    {(history.error || processing || unknown) && <button className="text-button" type="button" onClick={refresh}
      disabled={history.loading}>Actualizar estado del pago</button>}
    {error && <p role="alert" className="notice notice--error">{error}</p>}
  </section>;
}
