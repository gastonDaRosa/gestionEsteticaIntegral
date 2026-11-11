import { useEffect, useId, useRef } from 'react';
import Icon from './Icon.jsx';

/**
 * Modal accesible sobre la etiqueta nativa <dialog>: showModal() deja el resto de la
 * página inerte, mantiene el foco adentro y Escape dispara "cancel". Al cerrarse, el
 * foco vuelve al control que lo abrió. Se monta al abrir y se desmonta al cerrar.
 *
 * En el celular:
 * - variant "sheet" (por defecto) se muestra como hoja inferior. Si la hoja ya tiene un
 *   botón para volver (mobileClose=false), se oculta la X como en los diseños.
 * - variant "fullscreen" ocupa toda la pantalla, con la X a la izquierda y los botones fijos abajo.
 * - footerLayout "split" pone los botones lado a lado (el principal más ancho);
 *   "stack" los apila con la acción principal arriba.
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
  variant = 'sheet',
  mobileClose = true,
  footerLayout = 'stack',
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

  const classes = [
    'admin-dialog',
    `admin-dialog--${size}`,
    `admin-dialog--${variant}`,
    tone ? `admin-dialog--${tone}` : '',
    mobileClose ? '' : 'admin-dialog--no-mobile-close',
  ].filter(Boolean).join(' ');

  return (
    // El clic sobre el fondo (el propio <dialog>) cierra; Escape también, salvo mientras se guarda.
    <dialog
      ref={dialog}
      className={classes}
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
          <div className="admin-dialog__heading">
            <h2 id={titleId}>{title}</h2>
            {description && <p id={descriptionId} className="admin-dialog__description">{description}</p>}
          </div>
          <button type="button" className="icon-button admin-dialog__close" aria-label="Cerrar" disabled={busy}
            onClick={requestClose}>
            <Icon name="close" size={18} />
          </button>
        </div>
        <div className="admin-dialog__body">{children}</div>
        {footer && <div className={`admin-dialog__footer admin-dialog__footer--${footerLayout}`}>{footer}</div>}
      </div>
    </dialog>
  );
}
