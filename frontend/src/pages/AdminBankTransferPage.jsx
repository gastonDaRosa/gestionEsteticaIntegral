import { useEffect, useState } from 'react';
import { approveTransfer, downloadTransferProof, getBankTransferSettings,
  getPendingTransfers, rejectTransfer, saveBankTransferSettings } from '../api/bookingsApi.js';
import PageHeading from '../components/ui/PageHeading.jsx';
import '../styles/booking.css';

const FIELDS = [
  ['bankName', 'Banco'], ['accountHolder', 'Titular'], ['accountType', 'Tipo de cuenta'],
  ['accountNumber', 'Número de cuenta'], ['currency', 'Moneda'],
];

export default function AdminBankTransferPage() {
  const [details, setDetails] = useState(null);
  const [message, setMessage] = useState('');
  const [saving, setSaving] = useState(false);
  const [pending, setPending] = useState(null);
  const [reason, setReason] = useState({});
  const [reviewing, setReviewing] = useState(null);

  useEffect(() => {
    const controller = new AbortController();
    getBankTransferSettings(controller.signal).then(setDetails).catch(() => {
      if (!controller.signal.aborted) setMessage('No pudimos cargar la configuración bancaria.');
    });
    getPendingTransfers().then(setPending).catch(() => {
      if (!controller.signal.aborted) setMessage('No pudimos consultar las transferencias pendientes.');
    });
    return () => controller.abort();
  }, []);

  async function save(event) {
    event.preventDefault();
    setSaving(true);
    setMessage('');
    try {
      setDetails(await saveBankTransferSettings(details));
      setMessage('Datos de transferencia guardados.');
    } catch (error) {
      setMessage(error.message || 'No pudimos guardar los datos bancarios.');
    } finally {
      setSaving(false);
    }
  }

  async function review(proofId, decision) {
    setReviewing(proofId);
    setMessage('');
    try {
      if (decision === 'approve') await approveTransfer(proofId);
      else await rejectTransfer(proofId, reason[proofId]);
      setPending(await getPendingTransfers());
      setMessage(decision === 'approve' ? 'Transferencia aprobada y reserva confirmada.'
        : 'Comprobante rechazado y reserva cancelada.');
    } catch (error) {
      setMessage(error.message || 'No pudimos resolver la transferencia.');
    } finally {
      setReviewing(null);
    }
  }

  return <section className="container page-section booking-page">
    <PageHeading title="Datos de transferencia" description="Configurá la cuenta que verán los clientes al elegir transferencia bancaria." />
    {!details && !message && <p>Cargando datos bancarios…</p>}
    {details && <form className="booking-form booking-settings" onSubmit={save}>
      {FIELDS.map(([key, label]) => <label key={key}>{label}
        <input required maxLength={{ bankName: 120, accountHolder: 150,
          accountType: 80, accountNumber: 100, currency: 20 }[key]}
          value={details[key] || ''} onChange={(event) => setDetails({ ...details, [key]: event.target.value })} />
      </label>)}
      <label>Instrucciones adicionales
        <textarea maxLength={1000} value={details.instructions || ''}
          onChange={(event) => setDetails({ ...details, instructions: event.target.value })} />
      </label>
      <button className="button button--primary" disabled={saving} type="submit">
        {saving ? 'Guardando…' : 'Guardar datos bancarios'}
      </button>
    </form>}
    {message && <p role="status">{message}</p>}
    <div className="booking-list">
      <h2>Comprobantes pendientes de revisión</h2>
      {pending === null && <p>Cargando comprobantes…</p>}
      {pending?.length === 0 && <p>No hay comprobantes pendientes.</p>}
      {pending?.map((item) => <article className="booking-summary" key={item.proofId}>
        <h3>{item.clientName} · {item.serviceName}</h3>
        <p>Turno: {new Date(item.startsAt).toLocaleString('es-UY')}</p>
        <p>Reserva: {item.bookingId}</p>
        <button className="button button--secondary" type="button"
          onClick={() => downloadTransferProof(item.proofId).catch((error) => setMessage(error.message))}>
          Descargar comprobante
        </button>
        <div className="booking-review-actions">
          <button className="button button--primary" type="button" disabled={reviewing === item.proofId}
            onClick={() => review(item.proofId, 'approve')}>Aprobar transferencia</button>
          <label>Motivo del rechazo
            <input maxLength={500} value={reason[item.proofId] || ''}
              onChange={(event) => setReason({ ...reason, [item.proofId]: event.target.value })} />
          </label>
          <button className="button button--secondary" type="button"
            disabled={!reason[item.proofId]?.trim() || reviewing === item.proofId}
            onClick={() => review(item.proofId, 'reject')}>Rechazar</button>
        </div>
      </article>)}
    </div>
  </section>;
}
