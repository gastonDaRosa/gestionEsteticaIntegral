import { Link } from 'react-router-dom';
import Button from '../../../components/ui/Button.jsx';
import { longAppointment } from '../../../utils/dates.js';
import { cancellationConsequences } from '../bookingState.js';
import BookingDialog from './BookingDialog.jsx';

/**
 * Confirmación antes de cancelar un turno (CU14 pasos 4 y 5).
 * Cerrarla de cualquier forma no llama a la API (criterio 1 del #30).
 * Si el turno todavía se puede reprogramar (`rescheduleTo`), se ofrece cambiarlo de día antes de perderlo.
 */
export default function CancelBookingDialog({ booking, busy, error, onConfirm, onClose, rescheduleTo = null }) {
  return (
    <BookingDialog title="¿Cancelar tu turno?" busy={busy} onClose={onClose}
      subject={`${booking.serviceName}, ${longAppointment(booking.startsAt)}`}>
      {(close) => <>
        <ul className="client-dialog__notes">
          {cancellationConsequences(booking).map((note) => <li key={note}>{note}</li>)}
        </ul>
        {rescheduleTo && <p className="fine-print">¿Y si lo cambiás de día? <Link to={rescheduleTo}>Reprogramar el turno</Link></p>}
        {error && <p className="notice notice--error" role="alert">{error}</p>}
        <div className="client-dialog__actions">
          <Button variant="secondary" onClick={close} disabled={busy} data-autofocus>Volver</Button>
          <Button className="client-danger-button" onClick={onConfirm} disabled={busy}>
            {busy ? 'Cancelando…' : 'Sí, cancelar turno'}
          </Button>
        </div>
      </>}
    </BookingDialog>
  );
}
