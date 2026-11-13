import { useRegisterSW } from 'virtual:pwa-register/react';

/**
 * Registra el service worker de la PWA. Cuando se publica una versión nueva, no se
 * recarga sola (podría cortar un formulario a medio completar): avisa y la persona elige.
 */
export default function PwaUpdatePrompt() {
  const {
    needRefresh: [needRefresh, setNeedRefresh],
    updateServiceWorker,
  } = useRegisterSW({
    onRegisterError(error) {
      console.error('No se pudo registrar el service worker', error);
    },
  });

  if (!needRefresh) return null;
  return (
    <div className="pwa-update" role="status">
      <span>Hay una versión nueva de la app.</span>
      <button type="button" className="button button--primary" onClick={() => updateServiceWorker(true)}>
        Actualizar
      </button>
      <button type="button" className="button button--secondary" onClick={() => setNeedRefresh(false)}>
        Más tarde
      </button>
    </div>
  );
}
