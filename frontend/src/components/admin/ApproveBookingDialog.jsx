import Button from '../ui/Button.jsx';
import Dialog from './Dialog.jsx';
import Icon from './Icon.jsx';
import { formatLongDate, formatTime, isTransferPending } from '../../admin/bookingUtils.js';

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
      <div className="admin-callout">
        <span className="admin-callout__icon" aria-hidden="true"><Icon name="card" size={20} /></span>
        {isTransferPending(item)
          ? <p><strong>Pago por transferencia.</strong> Fijate que el dinero ya esté en la cuenta.</p>
          : <p><strong>Pago en efectivo en el local.</strong> El turno queda confirmado al aprobarlo.</p>}
      </div>
      {showProfessional && <p className="admin-warning">Con {item.professionalName}.</p>}
      {error && <p role="alert" className="admin-alert">{error}</p>}
    </Dialog>
  );
}
