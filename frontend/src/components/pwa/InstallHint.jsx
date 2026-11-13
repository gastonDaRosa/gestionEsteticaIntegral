import { useEffect, useState } from 'react';
import Icon from '../admin/Icon.jsx';

const DISMISSED_KEY = 'installHintDismissed';

/** iPhone/iPad fuera de la app instalada: ahí Safari no ofrece instalar por su cuenta. */
export function shouldShowIosInstallHint(nav = window.navigator, matchMedia = window.matchMedia) {
  const ios = /iPhone|iPad|iPod/.test(nav.userAgent)
    || (nav.platform === 'MacIntel' && nav.maxTouchPoints > 1);
  const standalone = nav.standalone === true || matchMedia?.('(display-mode: standalone)').matches;
  return ios && !standalone;
}

function wasDismissed() {
  try {
    return localStorage.getItem(DISMISSED_KEY) === '1';
  } catch {
    return false;
  }
}

/**
 * Invita a instalar el panel como app.
 * - Chrome/Edge (Android y compu) avisan con "beforeinstallprompt" que se puede instalar:
 *   guardamos ese evento y el botón "Instalar app" abre la ventana del navegador.
 * - Safari en iOS no permite instalar desde la página: se explican los pasos a mano.
 * No aparece dentro de la app ya instalada ni después de cerrarlo.
 */
export default function InstallHint() {
  const [dismissed, setDismissed] = useState(wasDismissed);
  const [ios] = useState(() => shouldShowIosInstallHint());
  const [installEvent, setInstallEvent] = useState(null);

  useEffect(() => {
    function onBeforeInstall(event) {
      event.preventDefault();
      setInstallEvent(event);
    }
    function onInstalled() {
      setInstallEvent(null);
    }
    window.addEventListener('beforeinstallprompt', onBeforeInstall);
    window.addEventListener('appinstalled', onInstalled);
    return () => {
      window.removeEventListener('beforeinstallprompt', onBeforeInstall);
      window.removeEventListener('appinstalled', onInstalled);
    };
  }, []);

  if (dismissed || (!ios && !installEvent)) return null;

  function dismiss() {
    try {
      localStorage.setItem(DISMISSED_KEY, '1');
    } catch {
      // Sin almacenamiento solo vuelve a aparecer en la próxima visita.
    }
    setDismissed(true);
  }

  async function install() {
    installEvent.prompt();
    await installEvent.userChoice.catch(() => null);
    // El evento sirve una sola vez; si no se instaló, el navegador puede volver a ofrecerlo.
    setInstallEvent(null);
  }

  return (
    <aside className="install-hint" aria-label="Instalar la app">
      {installEvent ? (
        <>
          <p><strong>Instalá el panel en este dispositivo</strong> para abrirlo como una app, sin el navegador.</p>
          <button type="button" className="button button--primary" onClick={install}>Instalar app</button>
        </>
      ) : (
        <p>
          <strong>Instalá el panel en tu iPhone.</strong> En Safari tocá Compartir
          <Icon name="share" size={16} /> y después <strong>Agregar a pantalla de inicio</strong>.
        </p>
      )}
      <button type="button" className="icon-button" aria-label="Cerrar aviso de instalación" onClick={dismiss}>
        <Icon name="close" size={18} />
      </button>
    </aside>
  );
}
