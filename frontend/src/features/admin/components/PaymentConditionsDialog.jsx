import { useEffect, useRef, useState } from 'react';
import { getPaymentConditions, getPaymentConditionsHistory, savePaymentConditions } from '../../../api/paymentConditionsApi.js';
import Dialog from './Dialog.jsx';
import Button from '../../../components/ui/Button.jsx';
import { formatDateTime } from '../../../utils/dates.js';
import { percentageAmount } from '../../../utils/paymentAmounts.js';

const money = (value) => Number.isFinite(Number(value))
  ? new Intl.NumberFormat('es-UY', { style: 'currency', currency: 'UYU' }).format(value) : 'Importe a revisar';

export default function PaymentConditionsDialog({ service, onClose, onSaved }) {
  const [current, setCurrent] = useState(null);
  const [draft, setDraft] = useState(null);
  const [history, setHistory] = useState([]);
  const [reviewing, setReviewing] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [attempt, setAttempt] = useState(0);
  const [loading, setLoading] = useState(true);
  const [dirty, setDirty] = useState(false);
  const saving = useRef(false);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    Promise.all([getPaymentConditions(service.id, controller.signal), getPaymentConditionsHistory(service.id, controller.signal)])
      .then(([data, revisions]) => {
        if (controller.signal.aborted) return;
        setCurrent(data); setDraft(data);
        setHistory(revisions); setDirty(false); setReviewing(false);
      }).catch((cause) => {
        if (!controller.signal.aborted) setError(cause.message || 'No se pudieron cargar las condiciones.');
      }).finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [service.id, attempt]);

  function change(key, value) {
    setDraft((previous) => ({ ...previous, [key]: value }));
    setDirty(true); setError('');
  }

  function review(event) {
    event.preventDefault();
    const value = Number(draft.depositValue);
    if (draft.paymentMode === 'DEPOSIT' && (!Number.isFinite(value) || !Number.isFinite(Number(requiredAmount)) || value < 0
      || (draft.depositType === 'PERCENTAGE' ? value <= 0 || value > 100 : value > Number(current.price)))) {
      setError('La seña debe estar entre 0 y el precio; el porcentaje debe ser mayor que 0 y hasta 100.'); return;
    }
    setError(''); setReviewing(true);
  }

  async function confirm() {
    if (saving.current) return;
    saving.current = true; setBusy(true); setError('');
    try {
      const result = await savePaymentConditions(service.id, {
        paymentMode: draft.paymentMode,
        depositType: draft.paymentMode === 'DEPOSIT' ? draft.depositType : null,
        depositValue: draft.paymentMode === 'DEPOSIT' ? String(draft.depositValue) : null,
        version: current.version,
      });
      onSaved(result);
    } catch (cause) {
      setError(cause.status === 409
        ? 'Otra persona modificó la configuración. Recargá las condiciones y revisá los cambios antes de guardar.'
        : cause.message || 'No se pudo guardar. Podés reintentar.');
      if (cause.status === 409) { setReviewing(false); setCurrent(null); }
    } finally { saving.current = false; setBusy(false); }
  }

  const requiredAmount = draft?.paymentMode === 'FULL_PAYMENT' ? Number(current?.price)
    : draft?.depositType === 'PERCENTAGE' && current && draft.depositValue !== ''
      ? Number(percentageAmount(current.price, draft.depositValue ?? 0))
    : Number(draft?.depositValue || 0);

  return <Dialog title="Condiciones de pago" description={service.name} onClose={onClose} busy={busy} dirty={dirty} size="lg" variant="fullscreen">
    {loading && <p role="status">Cargando condiciones…</p>}
    {error && <p role="alert" className="admin-alert service-error">{error}</p>}
    {!loading && !current && <Button variant="secondary" onClick={() => { setError(''); setAttempt((value) => value + 1); }}>Recargar condiciones</Button>}
    {!loading && current?.serviceStatus === 'INACTIVE' && <div className="admin-alert" role="alert">
      <p>El servicio está inactivo y ya no admite cambios de condiciones. Seleccioná otro servicio.</p>
      <Button onClick={onClose}>Volver a servicios</Button>
    </div>}
    {!loading && current && current.serviceStatus !== 'INACTIVE' && draft && <form className="service-form" onSubmit={review}>
      <p>Precio vigente: <strong>{money(current.price)}</strong></p>
      {!reviewing ? <fieldset disabled={busy}>
        <legend>Condiciones para nuevas reservas</legend>
        <div className="service-field"><label htmlFor="payment-mode">Modalidad</label>
          <select id="payment-mode" value={draft.paymentMode} onChange={(event) => {
            change('paymentMode', event.target.value);
            if (event.target.value === 'DEPOSIT' && !draft.depositType) {
              change('depositType', 'FIXED_AMOUNT'); change('depositValue', '0');
            }
          }}><option value="DEPOSIT">Seña</option><option value="FULL_PAYMENT">Pago total</option></select>
        </div>
        {draft.paymentMode === 'DEPOSIT' && <>
          <div className="service-field"><label htmlFor="deposit-type">Tipo de seña</label>
            <select id="deposit-type" value={draft.depositType} onChange={(event) => change('depositType', event.target.value)}>
              <option value="FIXED_AMOUNT">Importe fijo ($ UYU)</option><option value="PERCENTAGE">Porcentaje del precio</option>
            </select></div>
          <div className="service-field"><label htmlFor="deposit-value">{draft.depositType === 'PERCENTAGE' ? 'Porcentaje de seña' : 'Importe de seña ($ UYU)'}</label>
            <input id="deposit-value" type="number" required step="0.01" min={draft.depositType === 'PERCENTAGE' ? '0.01' : '0'}
              max={draft.depositType === 'PERCENTAGE' ? '100' : current.price} value={draft.depositValue ?? ''}
              onChange={(event) => change('depositValue', event.target.value)} /></div>
          <p className="payment-conditions-note">Si ingresás $0, la reserva no requiere anticipo y queda pendiente de aprobación administrativa.</p>
        </>}
        <p>Los medios de pago, las cuentas y los plazos se administran para todos los servicios en Configuración de pagos.</p>
      </fieldset> : <div className="admin-summary" aria-label="Resumen de condiciones">
        <p><strong>{draft.paymentMode === 'FULL_PAYMENT' ? 'Pago total' : 'Seña'}: {money(requiredAmount)}</strong></p>
        {draft.depositType === 'PERCENTAGE' && draft.paymentMode === 'DEPOSIT' && <p>{draft.depositValue}% del precio vigente.</p>}
      </div>}
      <p className="admin-warning">Los cambios se aplicarán únicamente a nuevas operaciones. Las reservas y pagos iniciados conservarán sus condiciones.</p>
      <div className="admin-dialog__footer">
        <Button variant="secondary" data-dialog-dismiss disabled={busy}>Cancelar</Button>
        {reviewing ? <><Button variant="secondary" disabled={busy} onClick={() => setReviewing(false)}>Volver a editar</Button>
          <Button disabled={busy} onClick={confirm}>{busy ? 'Guardando…' : 'Confirmar condiciones'}</Button></>
          : <Button type="submit">Revisar configuración</Button>}
      </div>
      {history.length > 0 && <details><summary>Historial de modificaciones ({history.length})</summary>
        <ul>{history.map((item) => <li key={item.id}>{formatDateTime(item.changedAt, 'short')} · {item.changedByName || 'Administración'}</li>)}</ul>
      </details>}
    </form>}
  </Dialog>;
}
