import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { getMyBooking } from '../api/bookingsApi.js';
import BookingStatus from '../components/BookingStatus.jsx';
import PageHeading from '../components/ui/PageHeading.jsx';
import '../styles/booking.css';

const MESSAGES = {
  aprobado: 'Terminaste el pago en Mercado Pago. Estamos verificándolo antes de confirmar el turno.',
  pendiente: 'Mercado Pago indicó que el pago sigue pendiente. Consultá el estado de tu turno más adelante.',
  rechazado: 'El intento de pago no se completó. Consultá el estado de tu reserva antes de reintentar.',
};

export default function MercadoPagoReturnPage() {
  const { bookingId, result } = useParams();
  const [booking, setBooking] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    let attempts = 0;
    let currentStatus = null;
    const refresh = async () => {
      try {
        const latest = await getMyBooking(bookingId);
        if (active) {
          currentStatus = latest.status;
          setBooking(latest);
          setError('');
        }
      } catch (cause) {
        if (active) setError(cause.status === 401
          ? 'Ingresá a tu cuenta para consultar el resultado del pago.'
          : 'No pudimos consultar la reserva. Intentá desde Mis turnos.');
      }
    };
    refresh();
    const timer = window.setInterval(() => {
      attempts += 1;
      if (attempts >= 15) {
        window.clearInterval(timer);
      } else if (!currentStatus || currentStatus === 'PENDING_PAYMENT') {
        refresh();
      }
    }, 4000);
    return () => { active = false; window.clearInterval(timer); };
  }, [bookingId]);

  return <section className="container page-section booking-page">
    <PageHeading title="Resultado del pago" description="Consultá el estado de tu reserva." />
    <div className="booking-success" role="status">
      <p>{MESSAGES[result] || 'Estamos consultando el resultado de Mercado Pago.'}</p>
      <p>El retorno a esta página no confirma el turno. Esperamos la verificación segura de Mercado Pago.</p>
      {booking && <BookingStatus booking={booking} />}
      {error && <p role="alert">{error}</p>}
      <Link className="button button--primary" to={'/mis-turnos/' + bookingId}>
        Ver detalle de la reserva
      </Link>
    </div>
  </section>;
}
