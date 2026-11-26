import Button from '../../../components/ui/Button.jsx';
import { longAppointment } from '../../../utils/dates.js';
import { cancellationConsequences } from '../bookingState.js';
import BookingDialog from './BookingDialog.jsx';

/**
 * Confirmación antes de cancelar un turno (CU14 pasos 4 y 5).
 * Cerrarla de cualquier forma no llama a la API (criterio 1 del #30).
 */
export default function CancelBookingDialog({ booking, busy, error, onConfirm, onClose }) {
  return (
    <BookingDialog title="¿Cancelar tu turno?" busy={busy} onClose={onClose}
      subject={`${booking.serviceName}, ${longAppointment(booking.startsAt)}`}>
      {(close) => <>
        <ul className="client-dialog__notes">
          {cancellationConsequences(booking).map((note) => <li key={note}>{note}</li>)}
        </ul>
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
