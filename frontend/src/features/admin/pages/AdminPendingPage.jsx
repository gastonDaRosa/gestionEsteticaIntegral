import { useCallback, useEffect, useState } from 'react';
import { useOutletContext, useSearchParams } from 'react-router-dom';
import { useAuth } from '../../../auth/AuthContext.jsx';
import {
  approveCashBooking,
  approveWithoutUpfrontBooking,
  approveTransfer,
  getStaffBookings,
  rejectCashBooking,
  rejectTransfer,
} from '../../../api/bookingsApi.js';
import {
  capitalize,
  deadlineLabel,
  isTransferPending,
  isUrgent,
  needsAction,
} from '../bookingUtils.js';
import { formatLongDate, formatTime } from '../../../utils/dates.js';
import { bookingReference } from '../../booking/bookingState.js';
import ApproveBookingDialog from '../components/ApproveBookingDialog.jsx';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import Button from '../../../components/ui/Button.jsx';
import Dialog from '../components/Dialog.jsx';
import FilterChips from '../components/FilterChips.jsx';
import BookingRefunds from '../components/BookingRefunds.jsx';
import PaymentProcessingReview from '../components/PaymentProcessingReview.jsx';
import LatePaymentIncidents from '../components/LatePaymentIncidents.jsx';
import StatusBadge from '../components/StatusBadge.jsx';
import TransferProofDialog from '../components/TransferProofDialog.jsx';
import Toast from '../components/Toast.jsx';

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

function RejectDialog({ item, busy, error, onConfirm, onClose }) {
  const transfer = isTransfer(item);
  const [reason, setReason] = useState(REJECT_REASONS[0]);
  const [detail, setDetail] = useState('');
  const [validation, setValidation] = useState('');
  const isOther = reason === OTHER_REASON;

  function submit(event) {
    event.preventDefault();
    const text = detail.trim();
    if (!transfer) {
      onConfirm(text);
      return;
    }
    if (isOther && !text) {
      setValidation('Escribí el motivo del rechazo.');
      return;
    }
    onConfirm(isOther ? text : text ? `${reason}. ${text}` : reason);
  }

  return (
    <Dialog title={`Rechazar el turno de ${item.clientName}`} onClose={onClose} busy={busy} mobileClose={false}
      dirty={detail.trim() !== ''} description={when(item)}>
      <form className="admin-dialog__body" onSubmit={submit} aria-label={transfer ? "Rechazar comprobante" : "Rechazar solicitud en efectivo"}>
        {transfer && <fieldset className="choice-chips">
          <legend>Motivo</legend>
          {REJECT_REASONS.map((option) => (
            <label key={option} className="choice-chip">
              <input type="radio" name="reject-reason" value={option} checked={reason === option}
                onChange={() => { setReason(option); setValidation(''); }} />
              {option}
            </label>
          ))}
        </fieldset>}
        <label className="admin-field">
          {!transfer ? <>Motivo del rechazo <small>Opcional</small></> : isOther ? 'Motivo del rechazo' : <>Mensaje para {firstName(item.clientName)} <small>Opcional</small></>}
          <textarea rows={2} maxLength={transfer ? 400 : 500} value={detail}
            placeholder={transfer && !isOther ? 'Podés volver a reservar cuando tengas el comprobante.' : ''}
            aria-invalid={Boolean(validation)} aria-describedby={validation ? 'reject-error' : undefined}
            onChange={(event) => { setDetail(event.target.value); setValidation(''); }} />
        </label>
        {validation && <p id="reject-error" role="alert" className="admin-alert">{validation}</p>}
        <p className="admin-warning">
          {transfer ? 'El turno se cancela' : 'La solicitud queda rechazada'} y el horario queda libre. <strong>No se puede deshacer.</strong>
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

/** Pestañas de la bandeja (solo administración): qué aprobar, pagos que llegaron mal y devoluciones. */
const TABS = [
  ['APPROVE', 'Aprobar'], ['PAYMENTS', 'Pagos'], ['REFUNDS', 'Devoluciones'],
];

function sum(...values) {
  return values.every((value) => value === null) ? null : values.reduce((total, value) => total + (value ?? 0), 0);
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
  const [searchParams, setSearchParams] = useSearchParams();
  const requestedTab = searchParams.get('ver');
  const tab = isAdmin && TABS.some(([value]) => value === requestedTab) ? requestedTab : 'APPROVE';
  const [continuations, setContinuations] = useState(null);
  const [lateIncidents, setLateIncidents] = useState(null);
  const [refunds, setRefunds] = useState(null);
  const tabCounts = { APPROVE: items?.length ?? null, PAYMENTS: sum(continuations, lateIncidents), REFUNDS: refunds };

  function changeTab(value) {
    setSearchParams(value === 'APPROVE' ? {} : { ver: value }, { replace: true });
  }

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
      if (cause.status === 409 || cause.code === 'BOOKING_HOLD_EXPIRED') {
        await load();
        refreshPending?.();
      }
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

  /**
   * Teclado del patrón de pestañas: Tab entra solo a la elegida y las flechas, Inicio y Fin mueven
   * el foco entre ellas. Elegir una cambia la dirección (?ver=), así que se activa con Enter o
   * Espacio y no al pasar con las flechas.
   */
  function moveBetweenTabs(event) {
    const tabs = [...event.currentTarget.querySelectorAll('[role="tab"]')];
    const current = tabs.indexOf(document.activeElement);
    if (current < 0) return;
    const next = { ArrowRight: current + 1, ArrowLeft: current - 1, Home: 0, End: tabs.length - 1 }[event.key];
    if (next === undefined) return;
    event.preventDefault();
    tabs[(next + tabs.length) % tabs.length].focus();
  }

  return (
    <section className="admin-page" aria-busy={items === null}>
      <PageHeading title="Pendientes" description={isAdmin
        ? 'Todo lo que espera una decisión tuya. Si vence el plazo de un turno, el horario se libera solo.'
        : 'Turnos en efectivo que esperan tu aprobación.'} />
      {isAdmin && <div className="segmented pending-tabs" role="tablist" aria-label="Qué revisar"
        onKeyDown={moveBetweenTabs}>
        {TABS.map(([value, label]) => <button key={value} type="button" role="tab" id={`pending-tab-${value}`}
          aria-selected={tab === value} tabIndex={tab === value ? 0 : -1} onClick={() => changeTab(value)}>
          {label}{tabCounts[value] !== null && <span className="filter-chip__count">{tabCounts[value]}</span>}
        </button>)}
      </div>}
      <div id="pending-panel-APPROVE" role={isAdmin ? 'tabpanel' : undefined}
        aria-labelledby={isAdmin ? 'pending-tab-APPROVE' : undefined} hidden={tab !== 'APPROVE'}
        className="admin-page">
      {loadError && <div role="alert" className="admin-alert">
        <p>{loadError}</p>
        <Button variant="secondary" onClick={() => load()}>Reintentar</Button>
      </div>}
      {items === null && !loadError && <p role="status">Cargando pendientes…</p>}
      {/* El filtro por medio de pago solo ayuda cuando la lista es larga. */}
      {items && items.length > 5 && <FilterChips label="Filtrar pendientes" options={filters}
        value={filter} onChange={setFilter} />}
      {items && visible.length === 0 && <p className="admin-empty">
        {items.length === 0 ? 'No hay turnos esperando aprobación.' : 'No hay pendientes con este filtro.'}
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
                  <span className="admin-muted">
                    {isAdmin && `Con ${item.professionalName} · `}Reserva <span className="mono">{bookingReference(item.bookingId)}</span>
                  </span>
                </p>
                {item.cashHistory && <p className="admin-muted">
                  Reservas anteriores: {item.cashHistory.previousBookings} · Inasistencias: {item.cashHistory.noShows}
                </p>}
                <div className="admin-actions admin-actions--fill">
                  {isTransfer(item) && <>
                    <Button variant="secondary" onClick={() => open('proof', item)}
                      aria-label={`Ver comprobante de ${item.clientName}`}>Ver comprobante</Button>
                  </>}
                  {(isTransfer(item) || item.status === 'PENDING_CASH_APPROVAL') &&
                    <Button variant="secondary" onClick={() => open('reject', item)}
                      aria-label={`Rechazar turno de ${item.clientName}`}>Rechazar</Button>}
                  <Button onClick={() => open('approve', item)}
                    aria-label={`Aprobar turno de ${item.clientName}`}>Aprobar</Button>
                </div>
              </article>
            </li>
          );
        })}
      </ul>}

      </div>

      {/* Las otras pestañas se montan igual (ocultas) para mostrar sus contadores. */}
      {isAdmin && <>
        <div id="pending-panel-PAYMENTS" role="tabpanel" aria-labelledby="pending-tab-PAYMENTS"
          hidden={tab !== 'PAYMENTS'} className="admin-page">
          <p className="admin-muted">Pagos que llegaron, pero el turno no quedó confirmado.</p>
          <PaymentProcessingReview onCount={setContinuations} />
          <LatePaymentIncidents onCount={setLateIncidents} />
        </div>
        <div id="pending-panel-REFUNDS" role="tabpanel" aria-labelledby="pending-tab-REFUNDS"
          hidden={tab !== 'REFUNDS'} className="admin-page">
          <BookingRefunds onCount={setRefunds} />
        </div>
      </>}

      {dialog?.type === 'approve' && <ApproveBookingDialog item={dialog.item} busy={busy} error={actionError}
        showProfessional={isAdmin} onClose={() => setDialog(null)}
        onConfirm={() => resolve(
          () => (isTransfer(dialog.item) ? approveTransfer(dialog.item.proofId) : dialog.item.paymentMethod === 'NO_UPFRONT' ? approveWithoutUpfrontBooking(dialog.item.bookingId) : approveCashBooking(dialog.item.bookingId)),
          `Turno de ${dialog.item.clientName} aprobado y confirmado.`,
        )} />}
      {dialog?.type === 'reject' && <RejectDialog item={dialog.item} busy={busy} error={actionError}
        onClose={() => setDialog(null)}
        onConfirm={(reason) => resolve(
          () => isTransfer(dialog.item) ? rejectTransfer(dialog.item.proofId, reason)
            : rejectCashBooking(dialog.item.bookingId, reason),
          isTransfer(dialog.item) ? 'Comprobante rechazado. El turno se canceló y el horario quedó libre.'
            : 'Solicitud rechazada. El horario quedó libre.',
        )} />}
      <Toast message={notice} onDismiss={() => setNotice('')} />
      {dialog?.type === 'proof' && <TransferProofDialog item={dialog.item} onClose={() => setDialog(null)} />}
    </section>
  );
}
