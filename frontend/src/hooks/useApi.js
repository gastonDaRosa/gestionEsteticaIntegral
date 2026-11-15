// @ts-check
import { useCallback, useEffect, useState } from 'react';

/**
 * Carga datos del backend con el ciclo de siempre resuelto en un solo lugar: cancela el pedido
 * anterior al cambiar los parámetros o desmontar, ignora respuestas viejas y permite reintentar.
 *
 * `request` recibe la señal de cancelación y devuelve una promesa. Envolvela en `useCallback`
 * con sus parámetros: cuando cambian, se vuelve a consultar.
 *
 * @template T
 * @param {(signal: AbortSignal) => Promise<T>} request
 * @param {{ enabled?: boolean, keepData?: boolean }} [options]
 *   enabled: false no consulta (por ejemplo, sin sesión).
 *   keepData: true conserva los datos anteriores mientras recarga, para no hacer parpadear la pantalla.
 * @returns {{ data: T | null, error: Error | null, loading: boolean, reload: () => void,
 *   setData: (value: T | ((current: T | null) => T)) => void }}
 */
export default function useApi(request, { enabled = true, keepData = false } = {}) {
  const [data, setData] = useState(null);
  const [error, setError] = useState(null);
  const [loading, setLoading] = useState(enabled);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    if (!enabled) {
      setLoading(false);
      return undefined;
    }
    const controller = new AbortController();
    setLoading(true);
    setError(null);
    if (!keepData) setData(null);
    request(controller.signal)
      .then((result) => { if (!controller.signal.aborted) setData(result); })
      .catch((cause) => { if (!controller.signal.aborted) setError(cause); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [request, enabled, keepData, attempt]);

  const reload = useCallback(() => setAttempt((value) => value + 1), []);
  return { data, error, loading, reload, setData };
}
