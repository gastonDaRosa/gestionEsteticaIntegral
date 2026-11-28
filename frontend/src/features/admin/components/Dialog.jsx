import { useEffect, useId, useRef, useState } from 'react';
import Icon from '../../../components/ui/Icon.jsx';
import useBackdropDismiss from '../../../hooks/useBackdropDismiss.js';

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
 *
 * Si dirty es true (hay cambios sin guardar), cerrar con la X, Escape, el fondo o un botón
 * con data-dialog-dismiss pide confirmar antes de descartar lo escrito.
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
  dirty = false,
}) {
  const dialog = useRef(null);
  const titleId = useId();
  const descriptionId = useId();
  const discardTitleId = useId();
  const [confirmingDiscard, setConfirmingDiscard] = useState(false);
  const keepEditingButton = useRef(null);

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

  useEffect(() => {
    if (confirmingDiscard) keepEditingButton.current?.focus();
  }, [confirmingDiscard]);

  function requestClose() {
    if (busy) return;
    if (dirty) setConfirmingDiscard(true);
    else onClose();
  }

  const backdrop = useBackdropDismiss(dialog, () => requestClose());

  function keepEditing() {
    setConfirmingDiscard(false);
    dialog.current?.querySelector('[data-autofocus]')?.focus();
  }

  const classes = [
    'admin-dialog',
    `admin-dialog--${size}`,
    `admin-dialog--${variant}`,
    tone ? `admin-dialog--${tone}` : '',
    mobileClose ? '' : 'admin-dialog--no-mobile-close',
  ].filter(Boolean).join(' ');

  return (
    // Tocar el fondo cierra (ver useBackdropDismiss); Escape también, salvo mientras se guarda.
    <dialog
      ref={dialog}
      className={classes}
      aria-labelledby={titleId}
      aria-describedby={description ? descriptionId : undefined}
      onCancel={(event) => {
        event.preventDefault();
        if (confirmingDiscard) keepEditing();
        else requestClose();
      }}
      onPointerDown={backdrop.onPointerDown}
      onClick={(event) => {
        if (event.target.closest?.('[data-dialog-dismiss]')) requestClose();
        else backdrop.onClick(event);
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
        {confirmingDiscard && (
          <div className="admin-dialog__discard" role="alertdialog" aria-modal="true" aria-labelledby={discardTitleId}>
            <div className="admin-dialog__discard-box">
              <p id={discardTitleId}><strong>¿Descartar los cambios?</strong> Lo que modificaste no se va a guardar.</p>
              <div className="admin-dialog__footer admin-dialog__footer--split">
                <button type="button" ref={keepEditingButton} className="button button--secondary"
                  onClick={keepEditing}>Seguir editando</button>
                <button type="button" className="button button--danger" onClick={onClose}>Descartar</button>
              </div>
            </div>
          </div>
        )}
      </div>
    </dialog>
  );
}
