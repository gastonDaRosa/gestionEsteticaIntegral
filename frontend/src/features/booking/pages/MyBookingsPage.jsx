import { useState } from 'react';
import { Link } from 'react-router-dom';
import { splitBookings } from '../bookingState.js';
import useMyBookings from '../hooks/useMyBookings.js';
import Button from '../../../components/ui/Button.jsx';
import EmptyState from '../../../components/ui/EmptyState.jsx';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import ChoiceChips from '../../../components/ui/ChoiceChips.jsx';
import BookingListItem from '../components/BookingListItem.jsx';

function RepeatLink({ booking }) {
  if (!booking.serviceId) return null;
  return <Link className="chip-link" to={'/tratamientos/' + booking.serviceId}
    aria-label={'Reservar de nuevo ' + booking.serviceName}>Repetir</Link>;
}

export default function MyBookingsPage() {
  const { bookings, error, reload } = useMyBookings();
  const [tab, setTab] = useState('upcoming');
  const { upcoming, past } = splitBookings(bookings || []);
  const list = tab === 'upcoming' ? upcoming : past;

  return <section className="container page-section client-page">
    <PageHeading title="Mis turnos" description="Tus reservas y lo que falta para confirmarlas." />
    {error && <div className="notice notice--error" role="alert"><p>{error}</p>
      <Button variant="secondary" onClick={reload}>Reintentar</Button></div>}
    {!error && bookings === null && <p role="status">Cargando tus turnos…</p>}
    {bookings?.length === 0 && <EmptyState title="Todavía no tenés reservas">
      <p>Elegí un tratamiento y un horario para pedir tu primer turno.</p>
      <Button to="/tratamientos">Reservar un turno</Button>
    </EmptyState>}
    {bookings?.length > 0 && <>
      <ChoiceChips label="Turnos a mostrar" value={tab} onChange={setTab} options={[
        { value: 'upcoming', label: `Próximos (${upcoming.length})` },
        { value: 'past', label: `Anteriores (${past.length})` },
      ]} />
      {list.length ? <div className="client-booking-list">
        {list.map((booking) => <BookingListItem key={booking.bookingId} booking={booking}
          action={tab === 'past' && <RepeatLink booking={booking} />} />)}
      </div> : <p className="empty-hint">{tab === 'upcoming'
        ? 'No tenés turnos próximos.' : 'Todavía no tenés turnos anteriores.'}</p>}
      {tab === 'upcoming' && <Button to="/tratamientos" variant="secondary">Reservar otro turno</Button>}
    </>}
  </section>;
}
