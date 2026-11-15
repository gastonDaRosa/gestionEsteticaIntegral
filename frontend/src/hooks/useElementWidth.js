import { useLayoutEffect, useRef, useState } from 'react';

/**
 * Ancho (en píxeles enteros) del elemento al que se asigna `ref`, para componentes de terceros
 * que piden un ancho fijo, como el botón de Google. Devuelve `null` hasta medirlo, así el
 * componente se dibuja una sola vez con el ancho correcto. Ignora cambios menores a `step`
 * píxeles para no volver a dibujarlo por diferencias que no se notan.
 * Sin ResizeObserver ni medidas (navegadores viejos o pruebas) devuelve `fallback`.
 */
export default function useElementWidth(fallback, step = 16) {
  const ref = useRef(null);
  const [width, setWidth] = useState(null);

  useLayoutEffect(() => {
    const element = ref.current;
    const update = (next) => setWidth((current) => (
      current !== null && Math.abs(current - next) < step ? current : next));
    const measured = Math.floor(element?.getBoundingClientRect().width || 0);
    update(measured > 0 ? measured : fallback);
    if (!element || typeof ResizeObserver === 'undefined') return undefined;
    const observer = new ResizeObserver(([entry]) => {
      const next = Math.floor(entry.contentRect.width);
      if (next > 0) update(next);
    });
    observer.observe(element);
    return () => observer.disconnect();
  }, [fallback, step]);

  return [ref, width];
}
