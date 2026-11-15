import { bookingTone, statusLabel } from '../../booking/bookingStatus.js';

/** Estado de la reserva como etiqueta de color (ámbar, violeta, verde o gris). */
export default function StatusChip({ booking, label }) {
  return <span className={`status-chip status-chip--${bookingTone(booking)}`}>{label || statusLabel(booking)}</span>;
}
