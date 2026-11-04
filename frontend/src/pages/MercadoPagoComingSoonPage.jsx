import { Link, useLocation } from 'react-router-dom';
import PageHeading from '../components/ui/PageHeading.jsx';
import '../styles/booking.css';

export default function MercadoPagoComingSoonPage() {
  const location = useLocation();
  return <section className="container page-section booking-page">
    <PageHeading title="Mercado Pago en construcción"
      description="Estamos preparando el pago en línea para las reservas." />
    <div className="booking-status" role="status">
      <p>Por ahora esta opción no permite pagar ni solicitar el turno. Podés volver y elegir transferencia o efectivo.</p>
    </div>
    <Link className="button button--primary" to={'/reservar' + location.search}>Elegir otro medio de pago</Link>
  </section>;
}
