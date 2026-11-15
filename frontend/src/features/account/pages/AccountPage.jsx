import { Link } from 'react-router-dom';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { splitBookings } from '../../booking/bookingState.js';
import useMyBookings from '../../booking/hooks/useMyBookings.js';
import useNow from '../../../hooks/useNow.js';
import Button from '../../../components/ui/Button.jsx';
import NextBookingCard from '../../booking/components/NextBookingCard.jsx';
import ServicePreview from '../../catalog/components/ServicePreview.jsx';

/** Último servicio realizado, para repetirlo con un toque. */
function lastAttended(past) {
  return past.find((booking) => booking.status === 'ATTENDED' && booking.serviceId);
}

/** Inicio de la clienta: primero su próximo turno, después cómo volver a reservar. */
export default function AccountPage() {
  const { profile } = useAuth();
  const now = useNow();
  const { bookings, error } = useMyBookings();
  const { upcoming, past } = splitBookings(bookings || [], now);
  const next = upcoming[0];
  const repeat = lastAttended(past);
  const name = profile?.firstName;

  return (
    <section className="container page-section client-page client-home">
      <h1 className="client-home__hello">{name ? `Hola, ${name}` : 'Hola'}</h1>
      {bookings === null && !error && <p role="status">Buscando tus turnos…</p>}
      {next && <NextBookingCard booking={next} now={now} />}
      {bookings && !next && <section className="next-booking next-booking--empty" aria-labelledby="next-empty-title">
        <h2 id="next-empty-title" className="section-label">Tu próximo turno</h2>
        <p className="next-booking__when">No tenés turnos reservados</p>
        <Button to="/tratamientos" className="button--on-dark">Reservar un turno</Button>
      </section>}
      {error && <p className="notice notice--error" role="alert">{error} <Link to="/mis-turnos">Ver mis turnos</Link></p>}
      {upcoming.length > 1 && <Link className="see-all" to="/mis-turnos">
        Tenés {upcoming.length} turnos próximos · Ver todos</Link>}

      {repeat && <section aria-labelledby="repeat-title">
        <h2 id="repeat-title" className="section-label">Reservá de nuevo</h2>
        <div className="repeat-card">
          <div>
            <strong>{repeat.serviceName}</strong>
            <span>con {repeat.professionalName}</span>
          </div>
          <Link className="chip-link" to={'/tratamientos/' + repeat.serviceId}
            aria-label={'Reservar de nuevo ' + repeat.serviceName}>Reservar</Link>
        </div>
      </section>}

      <ServicePreview title="Encontrá tu próximo tratamiento" />
    </section>
  );
}
