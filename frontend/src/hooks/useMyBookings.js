import { useCallback, useEffect, useState } from 'react';
import { getMyBookings } from '../api/bookingsApi.js';

/** Reservas de la clienta con estado de carga y error. bookings es null mientras carga. */
export default function useMyBookings() {
  const [bookings, setBookings] = useState(null);
  const [error, setError] = useState('');
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setError('');
    getMyBookings(controller.signal).then((data) => {
      if (!controller.signal.aborted) setBookings(data);
    }).catch(() => {
      if (!controller.signal.aborted) setError('No pudimos cargar tus turnos.');
    });
    return () => controller.abort();
  }, [attempt]);

  const reload = useCallback(() => setAttempt((value) => value + 1), []);
  return { bookings, error, reload };
}
