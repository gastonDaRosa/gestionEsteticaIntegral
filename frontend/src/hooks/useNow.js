import { useEffect, useState } from 'react';

/** Hora actual que se actualiza cada `intervalMs`, para cuentas regresivas. */
export default function useNow(intervalMs = 30000) {
  const [now, setNow] = useState(() => Date.now());
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), intervalMs);
    return () => clearInterval(timer);
  }, [intervalMs]);
  return now;
}
