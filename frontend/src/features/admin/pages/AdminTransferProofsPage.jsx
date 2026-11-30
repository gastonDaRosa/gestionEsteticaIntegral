import { useCallback, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { approveLateTransfer, getTransferProofHistory } from '../../../api/bookingsApi.js';
import useApi from '../../../hooks/useApi.js';
import { proofStatusLabel } from '../../../components/proofs/transferProofs.js';
import { statusLabel, statusTone } from '../../booking/bookingStatus.js';
import { bookingReference } from '../../booking/bookingState.js';
import { formatDateTime } from '../../../utils/dates.js';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import Button from '../../../components/ui/Button.jsx';
import StatusBadge from '../components/StatusBadge.jsx';
import TransferProofDialog from '../components/TransferProofDialog.jsx';
import LateTransferDialog from '../components/LateTransferDialog.jsx';
import Toast from '../components/Toast.jsx';
import '../../../styles/booking.css';

export const PAGE_SIZE = 20;

const REVIEW_FILTERS = [
  ['', 'Todos'], ['PENDING', 'En revisión'], ['ACCEPTED', 'Aceptados'], ['REJECTED', 'Rechazados'],
];

const BOOKING_FILTERS = [
  ['', 'Todas'],
  ['PENDING_TRANSFER_VALIDATION', 'Transferencia en revisión'],
  ['CONFIRMED', 'Confirmadas'],
  ['EXPIRED', 'Vencidas'],
  ['CANCELLED_BY_BUSINESS', 'Canceladas por la estética'],
  ['CANCELLED_BY_CLIENT', 'Canceladas por la clienta'],
  ['PENDING_ATTENDANCE_CONFIRMATION', 'Atención por confirmar'],
  ['ATTENDED', 'Atendidas'],
  ['NO_SHOW', 'Inasistencias'],
];

const REVIEW_TONES = { PENDING: 'warning', ACCEPTED: 'success', REJECTED: 'danger' };
const NOT_RECORDED = 'No registrado';
const recorded = (value) => value?.trim() || NOT_RECORDED;

function ProofRow({ item, onView, onLateReview }) {
  const reviewLabel = item.bookingStatus === 'CANCELLED_BY_BUSINESS'
    ? 'Revisar transferencia de reserva cancelada' : 'Revisar transferencia vencida';
  const booking = { status: item.bookingStatus, paymentMethod: 'BANK_TRANSFER' };
  return (
    <article className="booking-list-item">
      <div className="admin-proof-details">
        <h3>{item.clientName} · {item.serviceName}</h3>
        <p>
          Turno: {formatDateTime(item.startsAt)} · {item.professionalName} · Reserva{' '}
          <span className="mono">{bookingReference(item.bookingId)}</span>
        </p>
        <p>Enviado: {formatDateTime(item.submittedAt, 'short')}
          {item.reviewedAt && <> · Revisado: {formatDateTime(item.reviewedAt, 'short')}</>}</p>
        {item.reviewStatus === 'REJECTED' && <>
          <p className="admin-proof-rejection">Rechazado por: {recorded(item.rejectedBy)}</p>
          <p className="admin-proof-rejection">Motivo: {recorded(item.rejectionReason)}</p>
        </>}
        <dl className="proof-states">
          <div><dt>Comprobante</dt><dd>
            <StatusBadge tone={REVIEW_TONES[item.reviewStatus] || 'neutral'}>{proofStatusLabel(item.reviewStatus)}</StatusBadge>
          </dd></div>
          <div><dt>Reserva</dt><dd>
            <StatusBadge tone={statusTone(booking)}>{statusLabel(booking)}</StatusBadge>
          </dd></div>
        </dl>
      </div>
      <div className="booking-pending-actions">
        <button type="button" className="button button--secondary" onClick={() => onView(item)}
          aria-label={`Ver comprobante de ${item.clientName} del ${formatDateTime(item.submittedAt, 'short')}`}>
          Ver comprobante
        </button>
        {item.lateReviewAvailable && <button type="button" className="button button--primary"
          aria-label={item.bookingStatus === 'CANCELLED_BY_BUSINESS'
            ? `${reviewLabel} de ${item.clientName}` : `Revisar la transferencia vencida de ${item.clientName}`}
          onClick={() => onLateReview(item)}>
          {reviewLabel}
        </button>}
      </div>
    </article>
  );
}

function TransferProofHistory() {
  const [reviewStatus, setReviewStatus] = useState('');
  const [bookingStatus, setBookingStatus] = useState('');
  const [page, setPage] = useState(0);
  const [viewing, setViewing] = useState(null);
  const [reviewing, setReviewing] = useState(null);
  const [busy, setBusy] = useState(false);
  const [lateError, setLateError] = useState('');
  const [notice, setNotice] = useState('');
  const load = useCallback((signal) => getTransferProofHistory({ reviewStatus, bookingStatus, page, size: PAGE_SIZE },
    signal), [reviewStatus, bookingStatus, page]);
  const { data, error, loading, reload } = useApi(load, { keepData: true });
  const items = data?.items;
  const totalPages = data?.totalPages ?? 0;

  async function confirmLateReview() {
    const item = reviewing;
    setBusy(true);
    setLateError('');
    try {
      const result = await approveLateTransfer(item.proofId);
      setReviewing(null);
      setNotice(result.outcome === 'REFUND_PENDING'
        ? 'Transferencia acreditada. La reserva sigue cancelada y quedó una devolución pendiente.'
        : result.outcome === 'ALREADY_CONFIRMED'
        ? `El turno de ${item.clientName} ya estaba confirmado; no se repitió ningún cambio.`
        : `Transferencia confirmada. El turno de ${item.clientName} quedó confirmado.`);
      reload();
    } catch (cause) {
      // El backend explica si el turno pasó o el horario ya no está libre; en ese caso no se cambió nada.
      setLateError(cause.message || 'No pudimos confirmar la transferencia.');
    } finally {
      setBusy(false);
    }
  }

  // Cambiar un filtro vuelve a la primera página: la anterior puede no existir con el filtro nuevo.
  function changeFilter(setter) {
    return (event) => { setter(event.target.value); setPage(0); };
  }

  return (
    <section className="admin-page booking-page">
      <PageHeading title="Historial de comprobantes"
        description="Todos los comprobantes de transferencia, también los ya revisados o de reservas vencidas y canceladas." />
      <div className="agenda-toolbar">
        <label className="booking-professional-filter">Estado del comprobante
          <select value={reviewStatus} onChange={changeFilter(setReviewStatus)}>
            {REVIEW_FILTERS.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select>
        </label>
        <label className="booking-professional-filter">Estado de la reserva
          <select value={bookingStatus} onChange={changeFilter(setBookingStatus)}>
            {BOOKING_FILTERS.map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select>
        </label>
      </div>
      {error && <div role="alert" className="admin-alert">
        <p>{error.message || 'No pudimos cargar los comprobantes.'}</p>
        <Button variant="secondary" onClick={reload}>Reintentar</Button>
      </div>}
      {loading && <p role="status">{data ? 'Actualizando comprobantes…' : 'Cargando comprobantes…'}</p>}
      {items?.length === 0 && <p className="admin-empty">
        {page > 0 ? 'Esta página ya no tiene comprobantes.' : 'No hay comprobantes para estos filtros.'}
        {page > 0 && <> <button type="button" className="text-button" onClick={() => setPage(0)}>Ir a la primera página</button></>}
      </p>}
      {items?.length > 0 && <div className="booking-list" aria-label="Comprobantes">
        {items.map((item) => <ProofRow key={item.proofId} item={item} onView={setViewing}
          onLateReview={(selected) => { setLateError(''); setNotice(''); setReviewing(selected); }} />)}
      </div>}
      {data && (page > 0 || totalPages > 1) && <nav className="user-pagination" aria-label="Páginas de comprobantes">
        <Button variant="secondary" disabled={page === 0 || loading} onClick={() => setPage((value) => value - 1)}>Anterior</Button>
        <span>Página {page + 1} de {Math.max(totalPages, 1)} · {data.totalItems} comprobantes</span>
        <Button variant="secondary" disabled={page + 1 >= totalPages || loading} onClick={() => setPage((value) => value + 1)}>
          Siguiente
        </Button>
      </nav>}
      <Toast message={notice} onDismiss={() => setNotice('')} />
      {reviewing && <LateTransferDialog item={reviewing} busy={busy} error={lateError}
        onConfirm={confirmLateReview} onClose={() => setReviewing(null)} />}
      {viewing && <TransferProofDialog item={viewing}
        proof={{ proofId: viewing.proofId, reviewStatus: viewing.reviewStatus }} onClose={() => setViewing(null)} />}
    </section>
  );
}

export default function AdminTransferProofsPage() {
  const { isAuthenticated, role } = useAuth();
  if (!isAuthenticated) return <Navigate to="/ingresar" replace />;
  if (role !== 'ADMIN') return (
    <section className="admin-page">
      <PageHeading title="Acceso restringido" description="Solo la administración puede consultar todos los comprobantes." />
    </section>
  );
  return <TransferProofHistory />;
}
