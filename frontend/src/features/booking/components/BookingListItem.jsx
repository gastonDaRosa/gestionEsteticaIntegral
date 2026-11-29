import { Link } from 'react-router-dom';
import { dateParts, shortAppointment } from '../../../utils/dates.js';
import StatusChip from './StatusChip.jsx';

/** Fila de "Mis turnos": fecha como bloque, servicio, hora y estado. */
export default function BookingListItem({ booking, action, urgent = false }) {
  const { day, month } = dateParts(booking.startsAt);
  return (
    <article className={`booking-row${urgent ? ' client-row--urgent' : ''}`}>
      <div className="date-block" aria-hidden="true"><small>{month}</small><b>{day}</b></div>
      <div className="booking-row__text">
        <h3><Link className="stretched-link" to={'/mis-turnos/' + booking.bookingId}>{booking.serviceName}</Link></h3>
        <p className="client-row-when">{shortAppointment(booking.startsAt)} · {booking.professionalName}</p>
        <StatusChip booking={booking} />
        {urgent && booking.heldUntil && <p className="client-row-deadline">
          Hasta el {dateParts(booking.heldUntil).weekdayLong} a las {booking.heldUntil.slice(11, 16)}</p>}
      </div>
      {action}
    </article>
  );
}
