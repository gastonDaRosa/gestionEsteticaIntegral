import { useCallback, useEffect, useState } from 'react';
import { useOutletContext } from 'react-router-dom';
import {
  approveWithoutUpfrontBooking,
  approveCashBooking,
  approveTransfer,
  getStaffBookings,
} from '../../../api/bookingsApi.js';
import { bookingReference } from '../../booking/bookingState.js';
import StatusBadge from './StatusBadge.jsx';
import { statusLabel, statusTone } from '../../booking/bookingStatus.js';
import Toast from './Toast.jsx';
import ApproveBookingDialog from './ApproveBookingDialog.jsx';
import TransferProofDialog from './TransferProofDialog.jsx';
import TransferProofButtons from './TransferProofButtons.jsx';
import { formatDateTime } from '../../../utils/dates.js';

const FILTERS = [
  ['ACTION_REQUIRED', 'Pendientes de aprobación'],
  ['UPCOMING', 'Próximos'], ['PAST', 'Pasados'], ['ALL', 'Todos'],
  ['PENDING_PAYMENT', 'Pendiente de comprobante o pago'],
  ['PENDING_TRANSFER_VALIDATION', 'Transferencia en revisión'],
  ['PENDING_ADMIN_APPROVAL', 'Sin anticipo pendiente de aprobación'],
  ['PENDING_CASH_APPROVAL', 'Efectivo pendiente de aprobación'],
  ['CONFIRMED', 'Confirmados'], ['EXPIRED', 'Vencidos'],
  ['CASH_REJECTED', 'Solicitudes de efectivo rechazadas'],
  ['PAYMENT_REJECTED', 'Pago rechazado'],
  ['CANCELLED_BY_CLIENT', 'Cancelados por el cliente'],
  ['CANCELLED_BY_BUSINESS', 'Cancelados por la estética'],
  ['PENDING_ATTENDANCE_CONFIRMATION', 'Atención por confirmar'],
  ['ATTENDED', 'Atendidos'], ['NO_SHOW', 'Inasistencias'],
];

function matchesFilter(item, filter, canReviewTransfers) {
  if (filter === 'ALL') return true;
  if (filter === 'ACTION_REQUIRED') return (canReviewTransfers && item.status === 'PENDING_ADMIN_APPROVAL') || item.status === 'PENDING_CASH_APPROVAL'
    || (canReviewTransfers && item.status === 'PENDING_TRANSFER_VALIDATION' && Boolean(item.proofId));
  if (filter === 'PAST') return new Date(item.endsAt || item.startsAt).getTime() < Date.now();
  if (filter === 'UPCOMING') return new Date(item.startsAt).getTime() >= Date.now()
    && !['EXPIRED', 'PAYMENT_REJECTED', 'CASH_REJECTED', 'CANCELLED_BY_CLIENT', 'CANCELLED_BY_BUSINESS'].includes(item.status);
  return item.status === filter;
}

export default function StaffPendingBookings({
  professionalId = null, canReviewTransfers = false, initialFilter = 'ACTION_REQUIRED',
}) {
  const [bookings, setBookings] = useState(null);
  const [filter, setFilter] = useState(initialFilter);
  const [error, setError] = useState('');
  const [message, setMessage] = useState('');
  const [approving, setApproving] = useState(null);
  const [viewingProof, setViewingProof] = useState(null);
  const [busy, setBusy] = useState(false);
  const [approveError, setApproveError] = useState('');
  // Fuera del panel (sin Outlet) no hay contador que actualizar.
  const { refreshPending } = useOutletContext() ?? {};

  const refresh = useCallback(async (signal) => {
    try {
      setBookings(await getStaffBookings(professionalId, signal));
      setError('');
    } catch (cause) {
      if (!signal?.aborted) setError(cause.message || 'No pudimos cargar los turnos pendientes.');
    }
  }, [professionalId]);

  useEffect(() => {
    const controller = new AbortController();
    setBookings(null);
    refresh(controller.signal);
    return () => controller.abort();
  }, [refresh]);

  function openApproval(item) {
    setApproveError('');
    setMessage('');
    setApproving(item);
  }

  async function approve() {
    const item = approving;
    setBusy(true);
    setApproveError('');
    try {
      if (item.status === 'PENDING_ADMIN_APPROVAL') await approveWithoutUpfrontBooking(item.bookingId);
      else if (item.status === 'PENDING_CASH_APPROVAL') await approveCashBooking(item.bookingId);
      else await approveTransfer(item.proofId);
      setApproving(null);
      setMessage(`Turno de ${item.clientName} aprobado y confirmado.`);
      await refresh();
      refreshPending?.();
    } catch (cause) {
      setApproveError(cause.message || 'No pudimos aprobar el turno.');
    } finally {
      setBusy(false);
    }
  }

  const visible = bookings?.filter((item) => matchesFilter(item, filter, canReviewTransfers));
  return <div className="booking-list">
    <label className="booking-professional-filter">Estado o período
      <select value={filter} onChange={(event) => setFilter(event.target.value)}>
        {FILTERS.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
      </select>
    </label>
    {error && <p role="alert" className="booking-alert admin-alert">{error}</p>}
    <Toast message={message} onDismiss={() => setMessage('')} />
    {bookings === null && !error && <p role="status">Cargando turnos…</p>}
    {visible?.length === 0 && <p>No hay turnos para este filtro.</p>}
    {visible?.map((item) => <article className="booking-list-item" key={item.bookingId}>
      <div>
        <h3>{item.clientName} · {item.serviceName}</h3>
        <p>{item.professionalName} · {formatDateTime(item.startsAt)} · Reserva <span className="mono">{bookingReference(item.bookingId)}</span></p>
        <StatusBadge tone={statusTone(item)}>{statusLabel(item)}</StatusBadge>
        {item.heldUntil && <p>Plazo: {formatDateTime(item.heldUntil, 'short')}</p>}
      </div>
      <div className="booking-pending-actions">
        {/* Los comprobantes siguen disponibles después de aprobar o rechazar la transferencia.
            El backend solo envía los que esta sesión puede ver (ADMIN todos; colaborador, los de su
            profesional). Aprobar depende del estado del turno y es solo de ADMIN. */}
        <TransferProofButtons item={item}
          onView={(proof, index, total) => setViewingProof({ item, proof, index, total })} />
        {((canReviewTransfers && item.status === 'PENDING_ADMIN_APPROVAL') || item.status === 'PENDING_CASH_APPROVAL'
          || (item.status === 'PENDING_TRANSFER_VALIDATION' && item.proofId && canReviewTransfers)) &&
          <button className="button button--primary" type="button" disabled={busy}
            aria-label={`Aprobar turno de ${item.clientName}`}
            onClick={() => openApproval(item)}>
            {busy && approving?.bookingId === item.bookingId ? 'Aprobando…' : 'Aprobar turno'}
          </button>}
      </div>
    </article>)}
    {approving && <ApproveBookingDialog item={approving} busy={busy} error={approveError}
      showProfessional={canReviewTransfers} onConfirm={approve} onClose={() => setApproving(null)} />}
    {viewingProof && <TransferProofDialog {...viewingProof} onClose={() => setViewingProof(null)} />}
  </div>;
}
