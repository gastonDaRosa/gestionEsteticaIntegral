import { useCallback, useEffect, useState } from 'react';
import { getPaymentContinuations, retryPaymentContinuation } from '../../../api/paymentProcessingApi.js';
import useApi from '../../../hooks/useApi.js';
import Button from '../../../components/ui/Button.jsx';
import Dialog from './Dialog.jsx';
import StatusBadge from './StatusBadge.jsx';
import { bookingReference } from '../../booking/bookingState.js';
import { formatMoney } from '../../../utils/money.js';

const REFRESH_MS = 5000;

export default function PaymentProcessingReview({ onCount }) {
  const [page, setPage] = useState(0);
  const [busy, setBusy] = useState(false);
  const [selected, setSelected] = useState(null);
  const [actionError, setActionError] = useState('');
  const [message, setMessage] = useState('');
  const loadContinuations = useCallback(async (signal) => ({
    page,
    items: await getPaymentContinuations(page, signal),
  }), [page]);
  const { data, error, loading, reload } = useApi(loadContinuations, { keepData: true });
  const currentItems = data?.page === page ? data.items : null;
  const items = currentItems ?? [];
  const isEmpty = currentItems?.length === 0;

  useEffect(() => {
    if (loading || busy) return undefined;
    const refreshIfVisible = () => {
      if (document.visibilityState === 'visible') reload();
    };
    const timer = window.setTimeout(refreshIfVisible, REFRESH_MS);
    document.addEventListener('visibilitychange', refreshIfVisible);
    return () => {
      window.clearTimeout(timer);
      document.removeEventListener('visibilitychange', refreshIfVisible);
    };
  }, [busy, loading, page, reload]);

  useEffect(() => {
    if (page > 0 && isEmpty) setPage(0);
  }, [isEmpty, page]);

  // El contador de la pestaña usa la primera página (hasta 25): alcanza para saber si hay algo por revisar.
  useEffect(() => {
    if (page === 0 && currentItems) onCount?.(currentItems.length);
  }, [currentItems, onCount, page]);

  async function retry(id) {
    setBusy(true);
    setMessage('');
    setActionError('');
    try {
      const result = await retryPaymentContinuation(id);
      setSelected(null);
      setMessage(result.status === 'CONFIRMED' ? 'El turno quedó confirmado.'
        : result.status === 'REVIEW' ? 'El pago está aprobado; el turno requiere coordinación.'
          : 'El pago sigue aprobado. La confirmación del turno permanece pendiente de reintento.');
    } catch { setActionError('No pudimos reintentar la confirmación.'); }
    finally {
      setBusy(false);
      reload();
    }
  }
  return <section className="admin-section" aria-labelledby="payment-review-title">
    <h2 id="payment-review-title">Turnos sin confirmar con pago aprobado</h2>
    {message && <p role="status">{message}</p>}
    {error && <div className="admin-alert">
      <p role="alert">No pudimos cargar los turnos con pago aprobado.</p>
      <Button variant="secondary" onClick={reload}>Reintentar carga</Button>
    </div>}
    {loading && currentItems === null && <p role="status">Cargando turnos…</p>}
    {!error && isEmpty && page === 0 && <p className="admin-muted">No hay turnos con pago aprobado para revisar.</p>}
    {items.length > 0 && <ul className="pending-list">{items.map((item) => <li key={item.id}
      className="admin-card pending-card">
      <div className="pending-card__header">
        <div>
          <h3>Reserva <span className="mono">{bookingReference(item.bookingId)}</span></h3>
          <p className="admin-muted">Mercado Pago · {formatMoney(item.amount)} aprobado</p>
        </div>
        <StatusBadge tone={item.status === 'PENDING' ? 'danger' : 'warning'}>
          {item.status === 'PENDING' ? 'Confirmación pendiente' : 'Requiere coordinación'}</StatusBadge>
      </div>
      {item.status === 'PENDING' && <div className="admin-actions admin-actions--fill"><Button onClick={() => {
        setActionError('');
        setSelected(item);
      }}
        aria-label={'Reintentar confirmación de ' + bookingReference(item.bookingId)}>
        Reintentar confirmación</Button></div>}
    </li>)}</ul>}
    {(items.length === 25 || (page > 0 && !isEmpty)) && <div className="admin-actions">
      <Button variant="ghost" disabled={page === 0} onClick={() => setPage(page - 1)}>Turnos anteriores</Button>
      <Button variant="ghost" disabled={items.length !== 25} onClick={() => setPage(page + 1)}>Más turnos</Button>
    </div>}
    {selected && <Dialog title="¿Reintentar la confirmación del turno?"
      description={`Reserva ${bookingReference(selected.bookingId)}`}
      onClose={() => setSelected(null)} busy={busy} mobileClose={false}
      footer={<>
        <Button variant="secondary" onClick={() => setSelected(null)} disabled={busy}>Volver</Button>
        <Button onClick={() => retry(selected.id)} disabled={busy}>
          {busy ? 'Reintentando…' : 'Reintentar confirmación'}
        </Button>
      </>}>
      <p>El pago ya fue aprobado. Reintentar la confirmación no vuelve a cobrar.</p>
      {actionError && <p role="alert" className="admin-alert">{actionError}</p>}
    </Dialog>}
  </section>;
}
