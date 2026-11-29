import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';

/**
 * Avisa antes de salir de una pantalla con cambios sin guardar.
 *
 * - Cerrar o recargar la pestaña: el navegador muestra su propio aviso (beforeunload).
 * - Un enlace interno de la app: se frena la navegación y `target` queda con la dirección
 *   elegida, para mostrar una confirmación; `leave()` sigue hacia ahí y `stay()` la cancela.
 *
 * La app usa <BrowserRouter>, que no tiene useBlocker; por eso se escuchan los clics en fase de
 * captura, antes que los <Link>. El botón Atrás del navegador no se puede frenar de esta forma.
 */
export default function useLeaveGuard(active) {
  const navigate = useNavigate();
  const [target, setTarget] = useState(null);

  useEffect(() => {
    if (!active) return undefined;
    function warnOnUnload(event) {
      event.preventDefault();
      event.returnValue = '';
    }
    function holdLink(event) {
      if (event.defaultPrevented || event.button !== 0 || event.metaKey || event.ctrlKey
        || event.shiftKey || event.altKey) return;
      const link = event.target instanceof Element ? event.target.closest('a[href]') : null;
      if (!link || (link.target && link.target !== '_self') || link.hasAttribute('download')) return;
      const url = new URL(link.href, window.location.href);
      if (url.origin !== window.location.origin) return;
      if (url.pathname === window.location.pathname && url.search === window.location.search) return;
      event.preventDefault();
      event.stopPropagation();
      setTarget(url.pathname + url.search + url.hash);
    }
    window.addEventListener('beforeunload', warnOnUnload);
    document.addEventListener('click', holdLink, true);
    return () => {
      window.removeEventListener('beforeunload', warnOnUnload);
      document.removeEventListener('click', holdLink, true);
    };
  }, [active]);

  return {
    target,
    stay: () => setTarget(null),
    leave: () => {
      const next = target;
      setTarget(null);
      if (next) navigate(next);
    },
  };
}
