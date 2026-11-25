import { useEffect, useId, useRef } from 'react';
import Button from '../../../components/ui/Button.jsx';
import { longAppointment } from '../../../utils/dates.js';
import { cancellationConsequences } from '../bookingState.js';

/**
 * Confirmación antes de cancelar un turno (CU14 pasos 4 y 5). Usa el <dialog> nativo como el
 * Dialog del panel: showModal() deja el resto de la página inerte, Escape cierra y el foco vuelve
 * al botón que lo abrió. Cerrarlo de cualquier forma no llama a la API (criterio 1 del #30).
 */
export default function CancelBookingDialog({ booking, busy, error, onConfirm, onClose }) {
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

  return (
    <dialog ref={dialog} className="client-dialog" aria-labelledby={titleId}
      onCancel={(event) => { event.preventDefault(); requestClose(); }}
      onClick={(event) => { if (event.target === dialog.current) requestClose(); }}>
      <div className="client-dialog__surface">
        <h2 id={titleId}>¿Cancelar tu turno?</h2>
        <p className="client-dialog__subject">{booking.serviceName}, {longAppointment(booking.startsAt)}</p>
        <ul className="client-dialog__notes">
          {cancellationConsequences(booking).map((note) => <li key={note}>{note}</li>)}
        </ul>
        {error && <p className="notice notice--error" role="alert">{error}</p>}
        <div className="client-dialog__actions">
          <Button variant="secondary" onClick={requestClose} disabled={busy} data-autofocus>
            Volver
          </Button>
          <Button className="client-danger-button" onClick={onConfirm} disabled={busy}>
            {busy ? 'Cancelando…' : 'Sí, cancelar turno'}
          </Button>
        </div>
      </div>
    </dialog>
  );
}
