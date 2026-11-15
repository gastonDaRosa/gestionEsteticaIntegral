import { bookingTone } from '../../booking/bookingState.js';
import { bookingStatusInfo } from '../bookingStatusInfo.js';

/** Estado de la reserva como etiqueta de color (ámbar, violeta, verde o gris). */
export default function StatusChip({ booking, label }) {
  const [title] = bookingStatusInfo(booking);
  return <span className={`status-chip status-chip--${bookingTone(booking)}`}>{label || title}</span>;
}
