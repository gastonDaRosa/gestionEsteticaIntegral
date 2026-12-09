import { useEffect, useRef } from 'react';
import { useLocation } from 'react-router-dom';

export default function usePageNavigation() {
  const { pathname } = useLocation();
  const main = useRef(null);
  const previousPath = useRef(pathname);

  useEffect(() => {
    if (previousPath.current !== pathname) {
      window.scrollTo(0, 0);
      // preventScroll: sin esto el navegador desplaza hasta <main> y el encabezado queda oculto.
      main.current?.focus({ preventScroll: true });
      previousPath.current = pathname;
    }
    document.title = `${main.current?.querySelector('h1')?.textContent || 'Estética & Salud'} | Leniza Acuña`;
  }, [pathname]);

  return main;
}
