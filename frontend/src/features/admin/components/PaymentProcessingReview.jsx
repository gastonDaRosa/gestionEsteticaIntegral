import { useCallback, useState } from 'react';
import { getPaymentContinuations, retryPaymentContinuation } from '../../../api/paymentProcessingApi.js';
import useApi from '../../../hooks/useApi.js';
import Button from '../../../components/ui/Button.jsx';
import { bookingReference } from '../../booking/bookingState.js';
import { formatMoney } from '../../../utils/money.js';

export default function PaymentProcessingReview() {
  const [page, setPage] = useState(0);
  const [busy, setBusy] = useState(null);
  const [message, setMessage] = useState('');
  const loadContinuations = useCallback((signal) => getPaymentContinuations(page, signal), [page]);
  const continuations = useApi(loadContinuations);
  const reload = continuations.reload;
  async function retry(id) {
    setBusy(id); setMessage('');
    try {
      const result = await retryPaymentContinuation(id);
      setMessage(result.status === 'CONFIRMED' ? 'El turno quedó confirmado.'
        : result.status === 'REVIEW' ? 'El pago está aprobado; el turno requiere coordinación.'
          : 'El pago sigue aprobado. La confirmación del turno permanece pendiente de reintento.');
      reload();
    } catch { setMessage('No pudimos reintentar la confirmación.'); }
    finally { setBusy(null); }
  }
  return <section className="admin-card admin-section" aria-labelledby="payment-review-title">
    <h2 id="payment-review-title">Seguimiento de pagos en línea</h2>
    <p>Un pago aprobado puede tener el turno pendiente. Reintentar la confirmación no vuelve a cobrar.</p>
    <Button variant="secondary" onClick={reload}>Actualizar seguimiento</Button>
    {message && <p role="status">{message}</p>}
    {continuations.error && <p role="alert">No pudimos cargar el seguimiento. Actualizá para reintentar.</p>}
    {continuations.loading && <p role="status">Cargando turnos…</p>}
    <h3>Turnos pendientes o que requieren coordinación</h3>
    {continuations.data?.length === 0 && <p>No hay turnos para revisar en esta página.</p>}
    <ul>{continuations.data?.map((item) => <li key={item.id}>
      <strong>Reserva {bookingReference(item.bookingId)}: {item.status === 'PENDING' ? 'Pago aprobado, turno pendiente' : 'Requiere coordinación'}</strong>
      <p>{formatMoney(item.amount)} {item.currency}</p>
      {item.status === 'PENDING' && <Button disabled={Boolean(busy)} onClick={() => retry(item.id)}
        aria-label={'Reintentar confirmación de ' + bookingReference(item.bookingId)}>
        {busy === item.id ? 'Reintentando…' : 'Reintentar confirmación'}</Button>}
    </li>)}</ul>
    <div className="admin-actions">
      <Button variant="ghost" disabled={page === 0 || continuations.loading} onClick={() => setPage(page - 1)}>Turnos anteriores</Button>
      <Button variant="ghost" disabled={continuations.data?.length !== 25 || continuations.loading} onClick={() => setPage(page + 1)}>Más turnos</Button>
    </div>
  </section>;
}
