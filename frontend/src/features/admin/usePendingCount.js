import { useCallback, useEffect, useState } from 'react';
import { getLatePaymentIncidents, getStaffBookings } from '../../api/bookingsApi.js';
import { getBookingRefunds } from '../../api/bookingCancellationApi.js';
import { getPaymentContinuations } from '../../api/paymentProcessingApi.js';
import { needsAction } from './bookingUtils.js';

const REFRESH_MS = 60000;

const countOf = (result) => (result.status === 'fulfilled' && Array.isArray(result.value) ? result.value.length : 0);

/**
 * Cantidad de cosas que esperan al personal, para el contador del menú "Pendientes": turnos por
 * aprobar y, para la administradora, también pagos a revisar y devoluciones (las mismas tres
 * pestañas de la página). Si falla la consulta de turnos, el contador no se muestra; si falla una
 * de las otras, esa parte simplemente no suma.
 */
export default function usePendingCount(enabled, canReviewTransfers) {
  const [count, setCount] = useState(null);

  const refresh = useCallback(async (signal) => {
    if (!enabled) return;
    const others = canReviewTransfers
      ? [getPaymentContinuations(0, signal), getLatePaymentIncidents(signal), getBookingRefunds(signal)]
      : [];
    const [bookings, ...rest] = await Promise.allSettled([getStaffBookings(null, signal), ...others]);
    if (signal?.aborted) return;
    if (bookings.status !== 'fulfilled' || !Array.isArray(bookings.value)) {
      setCount(null);
      return;
    }
    const approvals = bookings.value.filter((item) => needsAction(item, canReviewTransfers)).length;
    setCount(rest.reduce((total, result) => total + countOf(result), approvals));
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
