import { useCallback, useId, useState } from 'react';
import { cancelStaffBooking, getCancellationPreview } from '../../../api/bookingCancellationApi.js';
import useApi from '../../../hooks/useApi.js';
import { formatDateTime } from '../../../utils/dates.js';
import { formatMoney } from '../../../utils/money.js';
import { paymentLabel, statusLabel } from '../bookingUtils.js';
import Dialog from './Dialog.jsx';

const PAYMENT_STATES = {
  APPROVED: 'Acreditado', APPROVED_BUT_BLOCKED: 'Acreditado, requiere resolución',
  PENDING: 'Pendiente', PENDING_VALIDATION: 'En revisión', PENDING_COLLECTION: 'Pendiente de cobro',
  REJECTED: 'Rechazado', REFUNDED: 'Devuelto', COMPENSATED: 'Compensado',
};

export default function StaffBookingCancellationDialog({ bookingId, onClose, onCurrent, onSaved }) {
  const load = useCallback((signal) => getCancellationPreview(bookingId, signal), [bookingId]);
  const { data: preview, error: loadError, setData } = useApi(load);
  const [reason, setReason] = useState('');
  const [voucherEffect, setVoucherEffect] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const formId = useId();

  async function confirm(event) {
    event.preventDefault();
    if (busy || !preview?.cancellable || !reason.trim() || (preview.reservedSessions > 0 && !voucherEffect)) return;
    setBusy(true);
    setError('');
    try {
      const result = await cancelStaffBooking(bookingId, {
        reviewToken: preview.reviewToken, reason: reason.trim(), voucherEffect: voucherEffect || null,
      });
      if (result.cancelled) {
        onSaved(result);
      } else {
        setData(result.current);
        setVoucherEffect('');
        onCurrent(result.current.booking);
        setError('La reserva cambió. Revisá los datos vigentes antes de continuar.');
      }
    } catch (cause) {
      setError(cause.message || 'No pudimos completar la cancelación.');
    } finally {
      setBusy(false);
    }
  }

  return <Dialog title="Cancelar reserva" onClose={onClose} busy={busy}
    footer={<>
      <button type="button" className="button button--secondary" onClick={onClose} disabled={busy}>Volver</button>
      {preview?.cancellable && <button type="submit" form={formId} className="button button--danger"
        disabled={busy || !reason.trim() || (preview.reservedSessions > 0 && !voucherEffect)}>
        {busy ? 'Cancelando…' : 'Confirmar cancelación'}
      </button>}
    </>}>
    {!preview && !loadError && <p role="status">Consultando el estado de la reserva…</p>}
    {loadError && <p role="alert">{loadError.message}</p>}
    {error && <p role="alert">{error}</p>}
    {preview && <>
      <p><strong>{preview.booking.clientName}</strong> · {preview.booking.serviceName}</p>
      <p>{formatDateTime(preview.booking.startsAt)} · {statusLabel(preview.booking)}</p>
      {preview.payments.length > 0 && <ul>
        {preview.payments.map((payment) => <li key={payment.id}>
          {paymentLabel(payment.method)} · {PAYMENT_STATES[payment.status] ?? payment.status} · {formatMoney(payment.amount)}
        </li>)}
      </ul>}
      {preview.restriction && <p>{preview.restriction}</p>}
      {preview.cancellable && <form id={formId} onSubmit={confirm}>
        <p>El horario quedará disponible según las reglas de la agenda.</p>
        <p>{preview.refundAmount > 0
          ? <>Quedará pendiente una devolución manual de <strong>{formatMoney(preview.refundAmount)}</strong>.</>
          : 'Actualmente no hay un pago acreditado para devolver.'}</p>
        {preview.reservedSessions > 0 && <label>
          Sesiones reservadas de cuponera ({preview.reservedSessions})
          <select required value={voucherEffect} disabled={busy} onChange={(event) => setVoucherEffect(event.target.value)}>
            <option value="">Elegí qué hacer con las sesiones</option>
            <option value="RELEASE">Liberar para una próxima reserva</option>
            <option value="CONSUME">Descontar de la cuponera</option>
          </select>
        </label>}
        <label>Motivo de la cancelación
          <textarea required maxLength={500} value={reason} disabled={busy}
            onChange={(event) => setReason(event.target.value)} />
        </label>
      </form>}
    </>}
  </Dialog>;
}
