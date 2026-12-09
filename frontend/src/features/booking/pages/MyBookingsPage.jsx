import { useState } from 'react';
import { Link } from 'react-router-dom';
import { needsClientAction, splitBookings } from '../bookingState.js';
import useNow from '../../../hooks/useNow.js';
import useMyBookings from '../hooks/useMyBookings.js';
import Button from '../../../components/ui/Button.jsx';
import EmptyState from '../../../components/ui/EmptyState.jsx';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import ChoiceChips from '../../../components/ui/ChoiceChips.jsx';
import BookingListItem from '../components/BookingListItem.jsx';

/** Lo que la clienta tiene que hacer para no perder el horario, como botón en la misma tarjeta. */
function ActionLink({ booking }) {
  const label = booking.paymentMethod === 'BANK_TRANSFER' ? 'Subir comprobante' : 'Pagar';
  return <Link className="button button--primary client-row-action" to={'/mis-turnos/' + booking.bookingId}
    aria-label={`${label}: ${booking.serviceName}`}>{label}</Link>;
}

function RepeatLink({ booking }) {
  if (!booking.serviceId) return null;
  return <Link className="chip-link" to={'/tratamientos/' + booking.serviceId}
    aria-label={'Reservar de nuevo ' + booking.serviceName}>Repetir</Link>;
}

export default function MyBookingsPage() {
  const { bookings, error, reload } = useMyBookings();
  const now = useNow();
  const [tab, setTab] = useState('upcoming');
  const { upcoming, past } = splitBookings(bookings || [], now);
  // Lo urgente (pagar o subir el comprobante antes de que venza) va primero y destacado.
  const urgent = upcoming.filter((booking) => needsClientAction(booking, now));
  const visible = tab === 'upcoming' ? upcoming.filter((booking) => !urgent.includes(booking)) : past;
  const emptyMessage = tab === 'upcoming' ? (urgent.length ? '' : 'No tenés turnos próximos.')
    : 'Todavía no tenés turnos anteriores.';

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
      {tab === 'upcoming' && urgent.length > 0 && <section className="client-urgent" aria-label="Requieren acción">
        {urgent.map((booking) => <BookingListItem key={booking.bookingId} booking={booking} urgent
          action={<ActionLink booking={booking} />} />)}
      </section>}
      {visible.length > 0 && <div className="client-booking-list">
        {visible.map((booking) => <BookingListItem key={booking.bookingId} booking={booking}
          action={tab === 'past' && <RepeatLink booking={booking} />} />)}
      </div>}
      {visible.length === 0 && emptyMessage && <p className="empty-hint">{emptyMessage}</p>}
      {tab === 'upcoming' && <Button to="/tratamientos" variant="secondary">Reservar otro turno</Button>}
    </>}
  </section>;
}
