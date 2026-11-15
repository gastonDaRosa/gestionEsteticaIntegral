import { Link } from 'react-router-dom';
import { needsClientAction } from '../../booking/bookingState.js';
import { remainingTime } from '../../utils/remainingTime.js';
import { shortAppointment } from '../../utils/businessDate.js';
import StatusChip from './StatusChip.jsx';

const isOnline = (booking) => booking.paymentMethod === 'MERCADO_PAGO';
const actionLabel = (booking) => (isOnline(booking) ? 'Pagar con Mercado Pago' : 'Subir comprobante');
const pendingLabel = (booking) => (isOnline(booking) ? 'Falta el pago' : 'Falta el comprobante');

/** Tarjeta destacada del inicio: el próximo turno y lo que falta hacer. */
export default function NextBookingCard({ booking, now = Date.now() }) {
  const action = needsClientAction(booking, now);
  const left = action && remainingTime(booking.heldUntil, now);
  return (
    <section className="next-booking" aria-labelledby="next-booking-title">
      <h2 id="next-booking-title" className="section-label">Tu próximo turno</h2>
      <p className="next-booking__when">{shortAppointment(booking.startsAt)}</p>
      <p className="next-booking__what">{booking.serviceName} · con {booking.professionalName}</p>
      <StatusChip booking={booking} label={left ? `${pendingLabel(booking)} · vence en ${left}` : undefined} />
      <Link className="button button--on-dark" to={'/mis-turnos/' + booking.bookingId}>
        {action ? actionLabel(booking) : 'Ver detalle'}
      </Link>
    </section>
  );
}
