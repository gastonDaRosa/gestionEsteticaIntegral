import { useEffect, useId, useState } from 'react';
import { getBookingRefunds, recordBookingRefund } from '../../../api/bookingCancellationApi.js';
import useApi from '../../../hooks/useApi.js';
import Button from '../../../components/ui/Button.jsx';
import { formatDateTime, formatLongDate } from '../../../utils/dates.js';
import { formatMoney } from '../../../utils/money.js';
import { bookingReference } from '../../booking/bookingState.js';
import { formatRange, paymentLabel } from '../bookingUtils.js';
import Dialog from './Dialog.jsx';
import StatusBadge from './StatusBadge.jsx';

function CancellationDetails({ payment, onClose }) {
  return <Dialog title="Detalle de la cancelación" onClose={onClose}
    description={`Reserva ${bookingReference(payment.bookingId)}`}
    footer={<Button variant="secondary" onClick={onClose}>Cerrar detalle</Button>}>
    <StatusBadge tone="neutral">Cancelada por la estética</StatusBadge>
    <dl className="admin-summary">
      <div><dt>Clienta</dt><dd>{payment.clientName}</dd></div>
      <div><dt>Servicio</dt><dd>{payment.serviceName}</dd></div>
      <div><dt>Profesional</dt><dd>{payment.professionalName || 'Sin registro'}</dd></div>
      <div><dt>Turno original</dt><dd>{payment.startsAt && payment.endsAt
        ? <>{formatLongDate(payment.startsAt)} · {formatRange(payment)}</> : 'Sin registro'}</dd></div>
      <div><dt>Fecha de cancelación</dt><dd>{payment.cancelledAt ? formatDateTime(payment.cancelledAt) : 'Sin registro'}</dd></div>
      <div><dt>Cancelada por</dt><dd>{payment.cancelledBy || 'Sin registro'}</dd></div>
      <div><dt>Motivo</dt><dd>{payment.cancellationReason || 'Sin registro'}</dd></div>
      <div><dt>Medio de pago</dt><dd>{paymentLabel(payment.method)}</dd></div>
      <div><dt>Importe acreditado</dt><dd>{formatMoney(payment.amount)}</dd></div>
    </dl>
  </Dialog>;
}

export default function BookingRefunds({ onCount }) {
  const { data, error: loadError, loading, reload } = useApi(getBookingRefunds, { keepData: true });
  useEffect(() => { if (data) onCount?.(data.length); }, [data, onCount]);
  const [details, setDetails] = useState(null);
  const [selected, setSelected] = useState(null);
  const [reference, setReference] = useState('');
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const formId = useId();

  async function confirm(event) {
    event.preventDefault();
    if (busy || !reference.trim()) return;
    setBusy(true);
    setError('');
    try {
      await recordBookingRefund(selected.bookingId, selected.paymentId, reference.trim());
      setSelected(null);
      reload();
    } catch (cause) {
      setError(cause.message || 'No pudimos registrar la devolución.');
    } finally {
      setBusy(false);
    }
  }

  return <section className="admin-section" aria-labelledby="booking-refunds-title">
    <h2 id="booking-refunds-title">Devoluciones pendientes</h2>
    {loadError && <div className="admin-alert">
      <p role="alert">No pudimos consultar las devoluciones pendientes.</p>
      <Button variant="secondary" onClick={reload}>Reintentar carga</Button>
    </div>}
    {loading && data === null && <p role="status">Cargando devoluciones…</p>}
    {!loading && !loadError && data?.length === 0 && <p className="admin-muted">No hay devoluciones pendientes.</p>}
    {data?.length > 0 && <ul className="pending-list">
      {data.map((payment) => <li key={payment.paymentId} className="admin-card pending-card">
        <div className="pending-card__header">
          <div>
            <h3>{payment.clientName}</h3>
            <p className="admin-muted">{payment.serviceName} · {paymentLabel(payment.method)}</p>
          </div>
          <strong>{formatMoney(payment.amount)}</strong>
        </div>
        <p className="pending-card__meta admin-muted">Reserva <span className="mono">{bookingReference(payment.bookingId)}</span></p>
        <div className="admin-actions admin-actions--fill">
          <Button variant="secondary" onClick={() => setDetails(payment)}>Ver cancelación</Button>
          <Button onClick={() => {
            setReference('');
            setError('');
            setSelected(payment);
          }}>Registrar devolución</Button>
        </div>
      </li>)}
    </ul>}
    {details && <CancellationDetails payment={details} onClose={() => setDetails(null)} />}
    {selected && <Dialog title="Registrar devolución realizada" onClose={() => setSelected(null)} busy={busy}
      footer={<>
        <button type="button" className="button button--secondary" onClick={() => setSelected(null)} disabled={busy}>Volver</button>
        <button type="submit" form={formId} className="button button--primary" disabled={busy || !reference.trim()}>
          {busy ? 'Registrando…' : 'Confirmar devolución realizada'}
        </button>
      </>}>
      <p>Confirmá que ya devolviste {formatMoney(selected.amount)} a {selected.clientName} y registrá la referencia.</p>
      <form id={formId} onSubmit={confirm}>
        <label className="admin-field">Referencia de la devolución
          <input required maxLength={500} value={reference} disabled={busy}
            onChange={(event) => setReference(event.target.value)} />
        </label>
      </form>
      {error && <p role="alert">{error}</p>}
    </Dialog>}
  </section>;
}
