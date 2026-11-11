import { useEffect, useId, useRef } from 'react';
import Icon from './Icon.jsx';

/**
 * Modal accesible sobre la etiqueta nativa <dialog>: showModal() deja el resto de la
 * página inerte, mantiene el foco adentro y Escape dispara "cancel". Al cerrarse, el
 * foco vuelve al control que lo abrió. En pantallas chicas se muestra como hoja inferior.
 * Se monta al abrir y se desmonta al cerrar: el componente padre decide cuándo existe.
 */
export default function Dialog({
  title,
  description,
  onClose,
  children,
  footer,
  busy = false,
  size = 'md',
  tone,
}) {
  const dialog = useRef(null);
  const titleId = useId();
  const descriptionId = useId();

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

  return (
    // El clic sobre el fondo (el propio <dialog>) cierra; Escape también, salvo mientras se guarda.
    <dialog
      ref={dialog}
      className={`admin-dialog admin-dialog--${size}${tone ? ` admin-dialog--${tone}` : ''}`}
      aria-labelledby={titleId}
      aria-describedby={description ? descriptionId : undefined}
      onCancel={(event) => {
        event.preventDefault();
        requestClose();
      }}
      onClick={(event) => {
        if (event.target === dialog.current) requestClose();
      }}
    >
      <div className="admin-dialog__surface">
        <span className="admin-dialog__handle" aria-hidden="true" />
        <div className="admin-dialog__header">
          <h2 id={titleId}>{title}</h2>
          <button type="button" className="icon-button" aria-label="Cerrar" disabled={busy}
            onClick={requestClose}>
            <Icon name="close" size={18} />
          </button>
        </div>
        {description && <p id={descriptionId} className="admin-dialog__description">{description}</p>}
        <div className="admin-dialog__body">{children}</div>
        {footer && <div className="admin-dialog__footer">{footer}</div>}
      </div>
    </dialog>
  );
}
