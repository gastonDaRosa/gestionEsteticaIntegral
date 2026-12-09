import Button from '../../../components/ui/Button.jsx';
import Dialog from './Dialog.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import { isTransferPending } from '../bookingUtils.js';
import { formatLongDate, formatTime } from '../../../utils/dates.js';

const money = new Intl.NumberFormat('es-UY', { style: 'currency', currency: 'UYU' });

/** Confirmación para aprobar un turno pendiente; la usan Pendientes y el Historial de la agenda. */
export default function ApproveBookingDialog({ item, busy, error, showProfessional, onConfirm, onClose }) {
  return (
    <Dialog title={`¿Aprobar el turno de ${item.clientName}?`}
      description={`${item.serviceName} · ${formatLongDate(item.startsAt)} · ${formatTime(item.startsAt)}`}
      onClose={onClose} busy={busy} mobileClose={false}
      footer={<>
        <Button variant="secondary" onClick={onClose} disabled={busy}>Volver</Button>
        <Button onClick={onConfirm} disabled={busy}>{busy ? 'Aprobando…' : 'Aprobar turno'}</Button>
      </>}>
      {isTransferPending(item) && item.requestedPaymentAmount != null && <p>
        Importe a verificar: <strong>{money.format(item.requestedPaymentAmount)}</strong>
      </p>}
      <div className="admin-callout">
        <span className="admin-callout__icon" aria-hidden="true"><Icon name="card" size={20} /></span>
        {isTransferPending(item)
          ? <p><strong>Pago por transferencia.</strong> Fijate que el dinero ya esté en la cuenta.</p>
          : item.paymentMethod === 'NO_UPFRONT'
            ? <p><strong>Sin anticipo.</strong> El turno queda confirmado al aprobarlo.</p>
          : <p><strong>Pago en efectivo en el local.</strong> El turno queda confirmado al aprobarlo.</p>}
      </div>
      {showProfessional && <p className="admin-warning">Con {item.professionalName}.</p>}
      {error && <p role="alert" className="admin-alert">{error}</p>}
    </Dialog>
  );
}
