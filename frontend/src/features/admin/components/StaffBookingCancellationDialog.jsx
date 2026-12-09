import { useCallback, useId, useState } from 'react';
import { cancelStaffBooking, getCancellationPreview } from '../../../api/bookingCancellationApi.js';
import useApi from '../../../hooks/useApi.js';
import { formatDateTime } from '../../../utils/dates.js';
import { formatMoney } from '../../../utils/money.js';
import { paymentLabel, statusLabel } from '../bookingUtils.js';
import Dialog from './Dialog.jsx';
import Icon from '../../../components/ui/Icon.jsx';

/** Motivos que se repiten; tocar uno completa el texto, que se puede editar. */
const QUICK_REASONS = ['Enfermedad o imprevisto', 'Cambio de agenda', 'Pedido de la clienta', 'Corte de luz o agua'];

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

  return <Dialog title="Cancelar la reserva" onClose={onClose} busy={busy}
    footer={<>
      <button type="button" className="button button--secondary" onClick={onClose} disabled={busy}>Volver</button>
      {preview?.cancellable && <button type="submit" form={formId} className="button button--danger"
        disabled={busy || !reason.trim() || (preview.reservedSessions > 0 && !voucherEffect)}>
        {busy ? 'Cancelando…' : 'Confirmar cancelación'}
      </button>}
    </>}>
    {!preview && !loadError && <p role="status">Consultando el estado de la reserva…</p>}
    {loadError && <p role="alert" className="admin-alert">{loadError.message}</p>}
    {error && <p role="alert" className="admin-alert">{error}</p>}
    {preview && <div className="admin-dialog__body">
      <dl className="admin-summary">
        <div><dt>Clienta</dt><dd>{preview.booking.clientName}</dd></div>
        <div><dt>Servicio</dt><dd>{preview.booking.serviceName}</dd></div>
        <div><dt>Turno</dt><dd>{formatDateTime(preview.booking.startsAt)}</dd></div>
        <div><dt>Estado</dt><dd>{statusLabel(preview.booking)}</dd></div>
        {preview.payments.map((payment) => <div key={payment.id}>
          <dt>{paymentLabel(payment.method)}</dt>
          <dd>{formatMoney(payment.amount)} · {PAYMENT_STATES[payment.status] ?? payment.status}</dd>
        </div>)}
      </dl>
      {preview.restriction && <p className="admin-alert">{preview.restriction}</p>}
      {preview.cancellable && <form id={formId} className="admin-dialog__body" onSubmit={confirm}>
        {/* La devolución es lo que más importa decidir: va destacada y dice dónde se sigue después. */}
        {preview.refundAmount > 0
          ? <div className="admin-callout admin-callout--warning">
            <span className="admin-callout__icon"><Icon name="alert" size={20} /></span>
            <p>Quedará pendiente una devolución manual de <strong>{formatMoney(preview.refundAmount)}</strong>.
              {' '}La vas a ver en Pendientes, en Devoluciones.</p>
          </div>
          : <p className="admin-muted">No hay un pago acreditado para devolver.</p>}
        {preview.reservedSessions > 0 && <label className="admin-field">
          Sesiones reservadas de cuponera ({preview.reservedSessions})
          <select required value={voucherEffect} disabled={busy} onChange={(event) => setVoucherEffect(event.target.value)}>
            <option value="">Elegí qué hacer con las sesiones</option>
            <option value="RELEASE">Liberar para una próxima reserva</option>
            <option value="CONSUME">Descontar de la cuponera</option>
          </select>
        </label>}
        <div className="quick-reasons" role="group" aria-label="Motivos frecuentes">
          {QUICK_REASONS.map((option) => <button key={option} type="button" disabled={busy}
            className={`choice-chip${reason === option ? ' is-selected' : ''}`}
            aria-pressed={reason === option} onClick={() => setReason(option)}>{option}</button>)}
        </div>
        <label className="admin-field">Motivo de la cancelación
          <textarea required rows={2} maxLength={500} value={reason} disabled={busy}
            placeholder="Elegí un motivo frecuente o escribilo"
            onChange={(event) => setReason(event.target.value)} />
        </label>
        <p className="admin-warning">El horario queda libre para otra reserva. <strong>No se puede deshacer.</strong></p>
      </form>}
    </div>}
  </Dialog>;
}
