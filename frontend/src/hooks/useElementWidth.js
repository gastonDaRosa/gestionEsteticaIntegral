import { useEffect, useRef, useState } from 'react';

/**
 * Ancho actual (en píxeles enteros) del elemento al que se asigna `ref`.
 * Sirve para componentes de terceros que piden un ancho fijo, como el botón de Google.
 * Sin ResizeObserver (navegadores viejos o pruebas) devuelve `fallback`.
 */
export default function useElementWidth(fallback) {
  const ref = useRef(null);
  const [width, setWidth] = useState(fallback);

  useEffect(() => {
    const element = ref.current;
    if (!element || typeof ResizeObserver === 'undefined') return undefined;
    const observer = new ResizeObserver(([entry]) => {
      const next = Math.floor(entry.contentRect.width);
      if (next > 0) setWidth(next);
    });
    observer.observe(element);
    return () => observer.disconnect();
  }, []);

  return [ref, width];
}
