import { Link } from 'react-router-dom';
import { dateParts } from '../../utils/businessDate.js';
import StatusChip from './StatusChip.jsx';

/** Fila de "Mis turnos": fecha como bloque, servicio, hora y estado. */
export default function BookingListItem({ booking, action }) {
  const { weekdayLong, day, month } = dateParts(booking.startsAt);
  return (
    <article className="booking-row">
      <div className="date-block" aria-hidden="true"><small>{month}</small><b>{day}</b></div>
      <div className="booking-row__text">
        <h3><Link className="stretched-link" to={'/mis-turnos/' + booking.bookingId}>{booking.serviceName}</Link></h3>
        <p>{weekdayLong} {day} de {month} · {booking.startsAt.slice(11, 16)} · {booking.professionalName}</p>
        <StatusChip booking={booking} />
      </div>
      {action}
    </article>
  );
}
