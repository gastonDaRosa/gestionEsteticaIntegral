import { getMyBookings } from '../../../api/bookingsApi.js';
import useApi from '../../../hooks/useApi.js';

/** Reservas de la clienta. bookings es null mientras carga; al reintentar se conservan las anteriores. */
export default function useMyBookings() {
  const { data, error, reload } = useApi(getMyBookings, { keepData: true });
  return { bookings: data, error: error ? 'No pudimos cargar tus turnos.' : '', reload };
}
