import { useCallback, useEffect, useState } from 'react';
import { getStaffBookings } from '../../api/bookingsApi.js';
import { needsAction } from './bookingUtils.js';

const REFRESH_MS = 60000;

/**
 * Cantidad de turnos que esperan una decisión del personal, para el contador del menú.
 * Si la consulta falla, el contador simplemente no se muestra.
 */
export default function usePendingCount(enabled, canReviewTransfers) {
  const [count, setCount] = useState(null);

  const refresh = useCallback(async (signal) => {
    if (!enabled) return;
    try {
      const bookings = await getStaffBookings(null, signal);
      if (!signal?.aborted && Array.isArray(bookings)) {
        setCount(bookings.filter((item) => needsAction(item, canReviewTransfers)).length);
      }
    } catch {
      if (!signal?.aborted) setCount(null);
    }
  }, [enabled, canReviewTransfers]);

  useEffect(() => {
    if (!enabled) return undefined;
    const controller = new AbortController();
    refresh(controller.signal);
    const timer = window.setInterval(() => refresh(controller.signal), REFRESH_MS);
    return () => {
      controller.abort();
      window.clearInterval(timer);
    };
  }, [enabled, refresh]);

  return [count, refresh];
}
