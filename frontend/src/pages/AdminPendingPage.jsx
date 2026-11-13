import { useCallback, useEffect, useState } from 'react';
import { useOutletContext } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';
import {
  approveCashBooking,
  approveWithoutUpfrontBooking,
  approveTransfer,
  fetchTransferProof,
  getStaffBookings,
  proofFileName,
  rejectTransfer,
} from '../api/bookingsApi.js';
import {
  capitalize,
  deadlineLabel,
  formatLongDate,
  formatTime,
  isTransferPending,
  isUrgent,
  needsAction,
} from '../admin/bookingUtils.js';
import ApproveBookingDialog from '../components/admin/ApproveBookingDialog.jsx';
import PageHeading from '../components/ui/PageHeading.jsx';
import Button from '../components/ui/Button.jsx';
import Dialog from '../components/admin/Dialog.jsx';
import FilterChips from '../components/admin/FilterChips.jsx';
import StatusBadge from '../components/admin/StatusBadge.jsx';
import Toast from '../components/admin/Toast.jsx';

const OTHER_REASON = 'Otro';
const REJECT_REASONS = [
  'No llegó la transferencia',
  'El monto no coincide',
  'No se lee el comprobante',
  OTHER_REASON,
];

const isTransfer = isTransferPending;

function bySoonestDeadline(a, b) {
  const deadline = (item) => new Date(item.heldUntil || item.startsAt).getTime();
  return deadline(a) - deadline(b);
}

const firstName = (name) => name.split(' ')[0];
const when = (item) => `${item.serviceName} · ${formatLongDate(item.startsAt)} · ${formatTime(item.startsAt)}`;

<<<<<<< feature/sprint-2-Analia
function ApproveDialog({ item, busy, error, showProfessional, onConfirm, onClose }) {
  return (
    <Dialog title={`¿Aprobar el turno de ${item.clientName}?`} description={when(item)} onClose={onClose} busy={busy}
      mobileClose={false}
      footer={<>
        <Button variant="secondary" onClick={onClose} disabled={busy}>Volver</Button>
        <Button onClick={onConfirm} disabled={busy}>{busy ? 'Aprobando…' : 'Aprobar turno'}</Button>
      </>}>
        {isTransfer(item) && item.requestedPaymentAmount != null && <p>Importe a verificar: <strong>
          {new Intl.NumberFormat('es-UY', { style: 'currency', currency: 'UYU' }).format(item.requestedPaymentAmount)}
        </strong></p>}
        <div className="admin-callout">
        <span className="admin-callout__icon" aria-hidden="true"><Icon name="card" size={20} /></span>
        {isTransfer(item)
          ? <p><strong>Pago por transferencia.</strong> Fijate que el dinero ya esté en la cuenta.</p>
          : item.paymentMethod === 'NO_UPFRONT' ? <p><strong>Sin anticipo.</strong> El turno queda confirmado al aprobarlo.</p>
          : <p><strong>Pago en efectivo en el local.</strong> El turno queda confirmado al aprobarlo.</p>}
      </div>
      {showProfessional && <p className="admin-warning">Con {item.professionalName}.</p>}
      {error && <p role="alert" className="admin-alert">{error}</p>}
    </Dialog>
  );
}

=======
>>>>>>> dev
function RejectDialog({ item, busy, error, onConfirm, onClose }) {
  const [reason, setReason] = useState(REJECT_REASONS[0]);
  const [detail, setDetail] = useState('');
  const [validation, setValidation] = useState('');
  const isOther = reason === OTHER_REASON;

  function submit(event) {
    event.preventDefault();
    const text = detail.trim();
    if (isOther && !text) {
      setValidation('Escribí el motivo del rechazo.');
      return;
    }
    onConfirm(isOther ? text : text ? `${reason}. ${text}` : reason);
  }

  return (
    <Dialog title={`Rechazar el turno de ${item.clientName}`} onClose={onClose} busy={busy} mobileClose={false}
      dirty={detail.trim() !== ''} description={when(item)}>
      <form className="admin-dialog__body" onSubmit={submit} aria-label="Rechazar comprobante">
        <fieldset className="choice-chips">
          <legend>Motivo</legend>
          {REJECT_REASONS.map((option) => (
            <label key={option} className="choice-chip">
              <input type="radio" name="reject-reason" value={option} checked={reason === option}
                onChange={() => { setReason(option); setValidation(''); }} />
              {option}
            </label>
          ))}
        </fieldset>
        <label className="admin-field">
          {isOther ? 'Motivo del rechazo' : <>Mensaje para {firstName(item.clientName)} <small>Opcional</small></>}
          <textarea rows={2} maxLength={400} value={detail}
            placeholder={isOther ? '' : 'Podés volver a reservar cuando tengas el comprobante.'}
            aria-invalid={Boolean(validation)} aria-describedby={validation ? 'reject-error' : undefined}
            onChange={(event) => { setDetail(event.target.value); setValidation(''); }} />
        </label>
        {validation && <p id="reject-error" role="alert" className="admin-alert">{validation}</p>}
        <p className="admin-warning">
          El turno se cancela y el horario queda libre. <strong>No se puede deshacer.</strong>
        </p>
        {error && <p role="alert" className="admin-alert">{error}</p>}
        <div className="admin-dialog__footer admin-dialog__footer--split">
          <Button variant="secondary" data-dialog-dismiss disabled={busy} data-autofocus>Volver</Button>
          <Button type="submit" variant="danger" disabled={busy}>
            {busy ? 'Rechazando…' : 'Rechazar turno'}
          </Button>
        </div>
      </form>
    </Dialog>
  );
}

function ProofDialog({ item, onClose }) {
  const [file, setFile] = useState(null);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    let url = null;
    fetchTransferProof(item.proofId)
      .then((blob) => {
        if (!active) return;
        url = URL.createObjectURL(blob);
        setFile({ url, type: blob.type });
      })
      .catch((cause) => { if (active) setError(cause.message || 'No pudimos abrir el comprobante.'); });
    return () => {
      active = false;
      if (url) URL.revokeObjectURL(url);
    };
  }, [item.proofId]);

  return (
    <Dialog title={`Comprobante de ${item.clientName}`} onClose={onClose} size="lg"
      footer={file && <a className="button button--secondary" href={file.url}
        download={proofFileName(item.proofId, file.type)}>Descargar comprobante</a>}>
      {!file && !error && <p role="status">Cargando comprobante…</p>}
      {error && <p role="alert" className="admin-alert">{error}</p>}
      {file && <div className="proof-preview">
        {file.type === 'application/pdf'
          ? <iframe src={file.url} title={`Comprobante de ${item.clientName} en PDF`} />
          : <img src={file.url} alt={`Comprobante de transferencia de ${item.clientName}`} />}
      </div>}
    </Dialog>
  );
}

export default function AdminPendingPage() {
  const { role } = useAuth();
  const isAdmin = role === 'ADMIN';
  const { refreshPending } = useOutletContext() ?? {};
  const [items, setItems] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [filter, setFilter] = useState('ALL');
  const [dialog, setDialog] = useState(null);
  const [busy, setBusy] = useState(false);
  const [actionError, setActionError] = useState('');
  const [notice, setNotice] = useState('');

  const load = useCallback(async (signal) => {
    try {
      const bookings = await getStaffBookings(null, signal);
      if (signal?.aborted) return;
      setItems(bookings.filter((item) => needsAction(item, isAdmin)).sort(bySoonestDeadline));
      setLoadError('');
    } catch (cause) {
      if (!signal?.aborted) setLoadError(cause.message || 'No pudimos cargar los pendientes.');
    }
  }, [isAdmin]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  function open(type, item) {
    setActionError('');
    setNotice('');
    setDialog({ type, item });
  }

  async function resolve(action, successMessage) {
    setBusy(true);
    setActionError('');
    try {
      await action();
      setDialog(null);
      setNotice(successMessage);
      await load();
      refreshPending?.();
    } catch (cause) {
      setActionError(cause.message || 'No pudimos completar la operación.');
    } finally {
      setBusy(false);
    }
  }

  const transfers = items?.filter(isTransfer) ?? [];
  const cash = items?.filter((item) => item.paymentMethod === 'CASH') ?? [];
  const withoutUpfront = items?.filter((item) => item.paymentMethod === 'NO_UPFRONT') ?? [];
  const visible = filter === 'BANK_TRANSFER' ? transfers : filter === 'CASH' ? cash : filter === 'NO_UPFRONT' ? withoutUpfront : items;
  const filters = [
    { value: 'ALL', label: 'Todos', count: items?.length ?? 0 },
    ...(isAdmin ? [{ value: 'BANK_TRANSFER', label: 'Transferencias', count: transfers.length }] : []),
    { value: 'CASH', label: 'Efectivo', count: cash.length },
    ...(isAdmin ? [{ value: 'NO_UPFRONT', label: 'Sin anticipo', count: withoutUpfront.length }] : []),
  ];

  return (
    <section className="admin-page" aria-busy={items === null}>
      <PageHeading title="Pendientes" description={isAdmin
        ? 'Turnos que esperan tu aprobación. Si vence el plazo, el horario se libera solo.'
        : 'Turnos en efectivo que esperan tu aprobación.'} />
      {loadError && <div role="alert" className="admin-alert">
        <p>{loadError}</p>
        <Button variant="secondary" onClick={() => load()}>Reintentar</Button>
      </div>}
      {items === null && !loadError && <p role="status">Cargando pendientes…</p>}
      {items && items.length > 0 && <FilterChips label="Filtrar pendientes" options={filters}
        value={filter} onChange={setFilter} />}
      {items && visible.length === 0 && <p className="admin-empty">
        {items.length === 0 ? 'No hay turnos esperando aprobación. Todo al día.' : 'No hay pendientes con este filtro.'}
      </p>}
      {visible && visible.length > 0 && <ul className="pending-list" aria-label="Turnos por aprobar">
        {visible.map((item) => {
          const deadline = deadlineLabel(item.heldUntil);
          return (
            <li key={item.bookingId}>
              <article className="admin-card pending-card" aria-label={`Turno de ${item.clientName}`}>
                <div className="pending-card__header">
                  <div>
                    <h2>{item.clientName}</h2>
                    <p className="admin-muted">
                      {item.serviceName} · {capitalize(formatLongDate(item.startsAt))}, {formatTime(item.startsAt)}
                    </p>
                  </div>
                  {deadline && <StatusBadge tone={isUrgent(item.heldUntil) ? 'warning' : 'info'}>{deadline}</StatusBadge>}
                </div>
                <p className="pending-card__meta">
                  <strong>{isTransfer(item) ? 'Transferencia · comprobante recibido' : item.paymentMethod === 'NO_UPFRONT' ? 'Sin anticipo · requiere aprobación' : 'Efectivo en el local'}</strong>
                  {isAdmin && <span className="admin-muted">Con {item.professionalName}</span>}
                </p>
                <div className="admin-actions admin-actions--fill">
                  {isTransfer(item) && <>
                    <Button variant="secondary" onClick={() => open('proof', item)}
                      aria-label={`Ver comprobante de ${item.clientName}`}>Ver comprobante</Button>
                    <Button variant="secondary" onClick={() => open('reject', item)}
                      aria-label={`Rechazar turno de ${item.clientName}`}>Rechazar</Button>
                  </>}
                  <Button onClick={() => open('approve', item)}
                    aria-label={`Aprobar turno de ${item.clientName}`}>Aprobar</Button>
                </div>
              </article>
            </li>
          );
        })}
      </ul>}

      {dialog?.type === 'approve' && <ApproveBookingDialog item={dialog.item} busy={busy} error={actionError}
        showProfessional={isAdmin} onClose={() => setDialog(null)}
        onConfirm={() => resolve(
          () => (isTransfer(dialog.item) ? approveTransfer(dialog.item.proofId) : dialog.item.paymentMethod === 'NO_UPFRONT' ? approveWithoutUpfrontBooking(dialog.item.bookingId) : approveCashBooking(dialog.item.bookingId)),
          `Turno de ${dialog.item.clientName} aprobado y confirmado.`,
        )} />}
      {dialog?.type === 'reject' && <RejectDialog item={dialog.item} busy={busy} error={actionError}
        onClose={() => setDialog(null)}
        onConfirm={(reason) => resolve(
          () => rejectTransfer(dialog.item.proofId, reason),
          'Comprobante rechazado. El turno se canceló y el horario quedó libre.',
        )} />}
      <Toast message={notice} onDismiss={() => setNotice('')} />
      {dialog?.type === 'proof' && <ProofDialog item={dialog.item} onClose={() => setDialog(null)} />}
    </section>
  );
}
