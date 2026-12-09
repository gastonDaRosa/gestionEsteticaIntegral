import { useCallback, useEffect, useRef, useState } from 'react';
import { getServiceAvailability } from '../../../api/catalogApi.js';

// Disponibilidad de varios días, para marcar en la tira de días cuáles tienen lugar.
// Hoy el backend responde un día por pedido, así que se piden en paralelo.
// Si más adelante existe un endpoint por rango (from/to), solo cambia este hook.
//
// sourceId identifica de dónde salen los horarios: el tratamiento al reservar o la reserva al
// reprogramarla. Por defecto se consulta el catálogo público; fetchDay(date, signal) permite usar otra
// fuente que devuelva la misma forma de horarios (Slot[]).
//
// days: { [fecha]: { status: 'loading' | 'ready' | 'error', slots: [] } }
export default function useDaysAvailability(sourceId, dates, { enabled = true, fetchDay } = {}) {
  const [days, setDays] = useState({});
  const [attempt, setAttempt] = useState(0);
  const key = dates.join(',');
  // La fuente se guarda en una ref para que una función nueva en cada render no repita los pedidos.
  const source = useRef(fetchDay);
  source.current = fetchDay;

  const load = useCallback((date, signal) => (source.current
    ? source.current(date, signal) : getServiceAvailability(sourceId, date, signal)), [sourceId]);

  useEffect(() => {
    if (!enabled || !sourceId || !key) return undefined;
    const controller = new AbortController();
    const list = key.split(',');
    setDays((current) => Object.fromEntries(list.map((date) =>
      [date, current[date]?.status === 'ready' ? current[date] : { status: 'loading', slots: [] }])));
    list.forEach((date) => {
      load(date, controller.signal)
        .then((slots) => ({ status: 'ready', slots }))
        .catch((error) => ({ status: 'error', slots: [], error }))
        .then((result) => {
          if (!controller.signal.aborted) setDays((current) => ({ ...current, [date]: result }));
        });
    });
    return () => controller.abort();
  }, [sourceId, key, enabled, attempt, load]);

  /** Vuelve a pedir todos los días visibles (por ejemplo, después de un error de red). */
  const retry = useCallback(() => {
    setDays({});
    setAttempt((value) => value + 1);
  }, []);

  /** Actualiza un día puntual, por ejemplo cuando un horario se ocupó mientras se elegía. */
  const refresh = useCallback(async (date, signal) => {
    const slots = await load(date, signal);
    setDays((current) => ({ ...current, [date]: { status: 'ready', slots } }));
    return slots;
  }, [load]);

  return { days, retry, refresh };
}
