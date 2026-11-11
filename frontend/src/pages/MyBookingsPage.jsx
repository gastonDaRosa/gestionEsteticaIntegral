import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { getMyBookings } from '../api/bookingsApi.js';
import { bookingStatusInfo } from '../components/bookingStatusInfo.js';
import Button from '../components/ui/Button.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import PageHeading from '../components/ui/PageHeading.jsx';
import '../styles/booking.css';
import { useAuth } from '../auth/AuthContext.jsx';
import StaffPendingBookings from '../components/StaffPendingBookings.jsx';

export default function MyBookingsPage() {
  const { role } = useAuth();
  const [bookings, setBookings] = useState(null);
  const [error, setError] = useState('');
  useEffect(() => {
    const controller = new AbortController();
    getMyBookings(controller.signal).then(setBookings).catch(() => {
      if (!controller.signal.aborted) setError('No pudimos cargar tus turnos. Actualizá la página para intentar nuevamente.');
    });
    return () => controller.abort();
  }, []);

  return <section className="container page-section booking-page">
    <PageHeading title="Mis turnos" description="Consultá el estado y los datos de tus reservas." />
    {role === 'COLLABORATOR' && <section aria-labelledby="staff-pending-title">
      <h2 id="staff-pending-title">Turnos a mi cargo pendientes de aprobación</h2>
      <StaffPendingBookings />
    </section>}
    {error && <div className="booking-alert" role="alert">{error}</div>}
    {!error && bookings === null && <p role="status">Cargando tus turnos…</p>}
    {bookings?.length === 0 && <EmptyState title="Aún no tenés reservas">
      <p>Elegí un tratamiento y un horario para solicitar tu primer turno.</p>
    </EmptyState>}
    {bookings?.length > 0 && <div className="booking-list">
      {bookings.map((booking) => <article className="booking-list-item" key={booking.bookingId}>
        <div>
          <h2>{booking.serviceName}</h2>
          <p>{booking.professionalName} · {new Date(booking.startsAt).toLocaleString('es-UY', { dateStyle: 'long', timeStyle: 'short', hourCycle: 'h23' })}</p>
          <p>{bookingStatusInfo(booking)[0]}</p>
        </div>
        <Link to={'/mis-turnos/' + booking.bookingId}>Ver detalle</Link>
      </article>)}
    </div>}
    <div className="hero-actions"><Button to="/tratamientos">Nueva reserva</Button>
      {role === 'ADMIN' && <Button to="/admin/turnos" variant="secondary">Panel de turnos</Button>}
      <Button to="/mi-cuenta" variant="secondary">Volver a mi cuenta</Button></div>
  </section>;
}
