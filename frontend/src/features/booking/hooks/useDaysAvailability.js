import { useCallback, useEffect, useState } from 'react';
import { getServiceAvailability } from '../../../api/catalogApi.js';

// Disponibilidad de varios días de un tratamiento, para marcar en la tira de días cuáles
// tienen lugar. Hoy el backend responde un día por pedido, así que se piden en paralelo.
// Si más adelante existe un endpoint por rango (from/to), solo cambia este hook.
//
// days: { [fecha]: { status: 'loading' | 'ready' | 'error', slots: [] } }
export default function useDaysAvailability(serviceId, dates, { enabled = true } = {}) {
  const [days, setDays] = useState({});
  const [attempt, setAttempt] = useState(0);
  const key = dates.join(',');

  useEffect(() => {
    if (!enabled || !serviceId || !key) return undefined;
    const controller = new AbortController();
    const list = key.split(',');
    setDays((current) => Object.fromEntries(list.map((date) =>
      [date, current[date]?.status === 'ready' ? current[date] : { status: 'loading', slots: [] }])));
    list.forEach((date) => {
      getServiceAvailability(serviceId, date, controller.signal)
        .then((slots) => ({ status: 'ready', slots }))
        .catch((error) => ({ status: 'error', slots: [], error }))
        .then((result) => {
          if (!controller.signal.aborted) setDays((current) => ({ ...current, [date]: result }));
        });
    });
    return () => controller.abort();
  }, [serviceId, key, enabled, attempt]);

  /** Vuelve a pedir todos los días visibles (por ejemplo, después de un error de red). */
  const retry = useCallback(() => {
    setDays({});
    setAttempt((value) => value + 1);
  }, []);

  /** Actualiza un día puntual, por ejemplo cuando un horario se ocupó mientras se elegía. */
  const refresh = useCallback(async (date, signal) => {
    const slots = await getServiceAvailability(serviceId, date, signal);
    setDays((current) => ({ ...current, [date]: { status: 'ready', slots } }));
    return slots;
  }, [serviceId]);

  return { days, retry, refresh };
}
