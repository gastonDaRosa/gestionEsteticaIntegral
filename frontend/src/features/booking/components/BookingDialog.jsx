import { useEffect, useId, useRef } from 'react';
import useBackdropDismiss from '../../../hooks/useBackdropDismiss.js';

/**
 * Confirmación modal del sitio de clientas (cancelar o reprogramar un turno). Usa el <dialog> nativo
 * como el Dialog del panel: showModal() deja el resto de la página inerte, Escape o un toque fuera
 * cierran y el foco vuelve al botón que lo abrió. Mientras busy, no se puede cerrar.
 * El botón con data-autofocus recibe el foco al abrir (conviene que sea "Volver", la opción segura).
 */
export default function BookingDialog({ title, subject, busy, onClose, children }) {
  const dialog = useRef(null);
  const titleId = useId();

  useEffect(() => {
    const element = dialog.current;
    const previousFocus = document.activeElement;
    if (typeof element.showModal === 'function') element.showModal();
    else element.setAttribute('open', '');
    element.querySelector('[data-autofocus]')?.focus();
    return () => {
      if (typeof element.close === 'function' && element.open) element.close();
      else element.removeAttribute('open');
      if (previousFocus instanceof HTMLElement && previousFocus.isConnected) previousFocus.focus();
    };
  }, []);

  function requestClose() {
    if (!busy) onClose();
  }

  const backdrop = useBackdropDismiss(dialog, requestClose);

  return (
    <dialog ref={dialog} className="client-dialog" aria-labelledby={titleId}
      onCancel={(event) => { event.preventDefault(); requestClose(); }}
      {...backdrop}>
      <div className="client-dialog__surface">
        <h2 id={titleId}>{title}</h2>
        {subject && <p className="client-dialog__subject">{subject}</p>}
        {children(requestClose)}
      </div>
    </dialog>
  );
}
