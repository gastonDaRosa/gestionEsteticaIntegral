import { useCallback, useEffect, useState } from 'react';
import { getPublicServices } from '../api/catalogApi.js';

/** Tratamientos publicados. services es null mientras carga. */
export default function usePublicServices() {
  const [services, setServices] = useState(null);
  const [error, setError] = useState(false);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setServices(null);
    setError(false);
    getPublicServices(controller.signal).then((data) => {
      if (!controller.signal.aborted) setServices(data);
    }).catch(() => {
      if (!controller.signal.aborted) setError(true);
    });
    return () => controller.abort();
  }, [attempt]);

  const retry = useCallback(() => setAttempt((value) => value + 1), []);
  return { services, error, retry };
}
