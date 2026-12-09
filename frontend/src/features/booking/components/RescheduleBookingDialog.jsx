import Button from '../../../components/ui/Button.jsx';
import { longAppointment } from '../../../utils/dates.js';
import { rescheduleConsequences } from '../bookingState.js';
import BookingDialog from './BookingDialog.jsx';

/**
 * Resumen antes de reprogramar (CU15 paso 7): el turno actual, el nuevo y el aviso de que es la única
 * reprogramación desde la web. Cerrarla no cambia nada: el horario nuevo no se retiene hasta confirmar.
 */
export default function RescheduleBookingDialog({ booking, startsAt, busy, error, onConfirm, onClose }) {
  return (
    <BookingDialog title="¿Cambiar tu turno?" subject={`${booking.serviceName} con ${booking.professionalName}`}
      busy={busy} onClose={onClose}>
      {(close) => <>
        <dl className="client-dialog__change">
          <div className="client-dialog__change-row client-dialog__change-row--previous">
            <dt>Antes</dt><dd>{longAppointment(booking.startsAt)}</dd>
          </div>
          <div className="client-dialog__change-row">
            <dt>Ahora</dt><dd>{longAppointment(startsAt)}</dd>
          </div>
        </dl>
        <ul className="client-dialog__notes">
          {rescheduleConsequences(booking).map((note) => <li key={note}>{note}</li>)}
        </ul>
        {error && <p className="notice notice--error" role="alert">{error}</p>}
        <div className="client-dialog__actions">
          <Button variant="secondary" onClick={close} disabled={busy} data-autofocus>Volver</Button>
          <Button onClick={onConfirm} disabled={busy}>{busy ? 'Cambiando…' : 'Sí, cambiar turno'}</Button>
        </div>
      </>}
    </BookingDialog>
  );
}
