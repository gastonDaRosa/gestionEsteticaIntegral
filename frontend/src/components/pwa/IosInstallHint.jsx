import { useState } from 'react';
import Icon from '../admin/Icon.jsx';

const DISMISSED_KEY = 'iosInstallHintDismissed';

/**
 * Safari en iPhone/iPad no ofrece instalar la app por su cuenta (no existe el aviso de
 * Chrome), así que explicamos el paso manual. Solo se muestra en iOS, fuera de la app
 * instalada y hasta que la persona lo cierre.
 */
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

export default function IosInstallHint() {
  const [visible, setVisible] = useState(() => shouldShowIosInstallHint() && !wasDismissed());
  if (!visible) return null;

  function dismiss() {
    try {
      localStorage.setItem(DISMISSED_KEY, '1');
    } catch {
      // Sin almacenamiento solo vuelve a aparecer en la próxima visita.
    }
    setVisible(false);
  }

  return (
    <aside className="ios-install-hint" aria-label="Instalar la app">
      <p>
        <strong>Instalá el panel en tu iPhone.</strong> En Safari tocá Compartir
        <Icon name="share" size={16} /> y después <strong>Agregar a pantalla de inicio</strong>.
      </p>
      <button type="button" className="icon-button" aria-label="Cerrar aviso de instalación" onClick={dismiss}>
        <Icon name="close" size={18} />
      </button>
    </aside>
  );
}
