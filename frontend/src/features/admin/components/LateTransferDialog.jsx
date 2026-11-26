import { useId, useState } from 'react';
import Button from '../../../components/ui/Button.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import Dialog from './Dialog.jsx';
import { formatMoney } from '../../../utils/money.js';
import { formatLongDate, formatTime } from '../../../utils/dates.js';

/**
 * Confirmación explícita de la revisión tardía de una transferencia: ADMIN declara que verificó el dinero
 * antes de que se habilite el botón. El backend confirma el turno solo si sigue siendo futuro y libre.
 * @param {{ item: { clientName: string, serviceName: string, startsAt: string, amount: number, bookingStatus?: string },
 *   busy: boolean, error: string, onConfirm: () => void, onClose: () => void }} props
 */
export default function LateTransferDialog({ item, busy, error, onConfirm, onClose }) {
  const [verified, setVerified] = useState(false);
  const checkId = useId();
  const cancelled = item.bookingStatus === 'CANCELLED_BY_BUSINESS';
  return (
    <Dialog title={cancelled ? `Revisar transferencia de ${item.clientName}`
      : `Revisar la transferencia vencida de ${item.clientName}`}
      description={`${item.serviceName} · ${formatLongDate(item.startsAt)} · ${formatTime(item.startsAt)}`}
      onClose={onClose} busy={busy} mobileClose={false}
      footer={<>
        <Button variant="secondary" onClick={onClose} disabled={busy}>Volver</Button>
        <Button onClick={onConfirm} disabled={busy || !verified}>
          {busy ? 'Confirmando…' : cancelled ? 'Registrar acreditación' : 'Confirmar transferencia y turno'}
        </Button>
      </>}>
      <div className="admin-callout">
        <span className="admin-callout__icon" aria-hidden="true"><Icon name="alert" size={20} /></span>
        {cancelled
          ? <p>La reserva seguirá cancelada y quedará pendiente devolver el importe acreditado.</p>
          : <p>
          <strong>La reserva venció sin que se revisara el comprobante.</strong> Si confirmás, el turno queda
          confirmado solo si todavía no pasó y el horario sigue libre. Si no, no se cambia nada y hay que
          coordinar con la clienta; no se hace ninguna devolución automática.
        </p>}
      </div>
      <p>Importe a verificar: <strong>{formatMoney(item.amount)}</strong></p>
      <label htmlFor={checkId} className="admin-check">
        <input id={checkId} type="checkbox" checked={verified} disabled={busy}
          onChange={(event) => setVerified(event.target.checked)} />
        Verifiqué en la cuenta bancaria que la transferencia se acreditó.
      </label>
      {error && <p role="alert" className="admin-alert">{error}</p>}
    </Dialog>
  );
}
