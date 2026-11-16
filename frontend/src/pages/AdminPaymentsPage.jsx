import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';
import { getPaymentSettings, savePaymentSettings } from '../api/bookingsApi.js';
import PageHeading from '../components/ui/PageHeading.jsx';
import Button from '../components/ui/Button.jsx';
import Toast from '../components/admin/Toast.jsx';

const FIELDS = [
  ['bankName', 'Banco', 120],
  ['accountHolder', 'Titular', 150],
  ['accountType', 'Tipo de cuenta', 80],
  ['accountNumber', 'Número de cuenta', 100],
  ['currency', 'Moneda', 20],
];

function PaymentsContent() {
  const [details, setDetails] = useState(null);
  const [loadError, setLoadError] = useState('');
  const [message, setMessage] = useState(null);
  const [saving, setSaving] = useState(false);
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setLoadError('');
    getPaymentSettings(controller.signal).then((value) => {
      if (!controller.signal.aborted) setDetails(value);
    }).catch(() => {
      if (!controller.signal.aborted) setLoadError('No pudimos cargar la configuración bancaria.');
    });
    return () => controller.abort();
  }, [attempt]);

  async function save(event) {
    event.preventDefault();
    setSaving(true);
    setMessage(null);
    try {
      setDetails(await savePaymentSettings(details));
      setMessage({ ok: true, text: 'Configuración de pagos guardada.' });
    } catch (error) {
      setMessage({ ok: false, text: error.message || 'No pudimos guardar los datos bancarios.' });
      if (error.status === 409) {
        setDetails(null);
        setLoadError('La configuración cambió. Recargá y revisá los valores antes de guardar.');
      }
    } finally {
      setSaving(false);
    }
  }

  const change = (key, value) => setDetails((current) => ({ ...current, [key]: value }));
  const changeAccount = (index, key, value) => setDetails((current) => ({ ...current,
    accounts: current.accounts.map((account, position) => position === index ? { ...account, [key]: value } : account),
  }));
  const emptyAccount = () => ({ bankName: '', accountHolder: '', accountType: '', accountNumber: '', currency: 'UYU', instructions: '' });

  return (
    <section className="admin-page">
      <PageHeading title="Configuración de pagos"
        description="Medios de pago, cuentas bancarias y plazos para todos los servicios." />
      {loadError && <p role="alert" className="admin-alert">{loadError}</p>}
      {loadError && <Button variant="secondary" onClick={() => setAttempt((value) => value + 1)}>Recargar configuración</Button>}
      {!details && !loadError && <p role="status">Cargando datos bancarios…</p>}
      {details && <form className="admin-card admin-section" onSubmit={save} aria-label="Configuración de pagos">
        <fieldset disabled={saving}>
          <legend>Medios aceptados para todos los servicios</legend>
          <label className="booking-method"><input type="checkbox" checked={details.transferEnabled}
            onChange={(event) => change('transferEnabled', event.target.checked)} />Transferencia bancaria</label>
          <label className="booking-method"><input type="checkbox" checked={details.mercadoPagoEnabled}
            disabled={!details.mercadoPagoAvailable && !details.mercadoPagoEnabled}
            onChange={(event) => change('mercadoPagoEnabled', event.target.checked)} />Mercado Pago</label>
          {!details.mercadoPagoAvailable && <p>Mercado Pago requiere configurar la integración antes de habilitarlo.</p>}
          <label className="booking-method"><input type="checkbox" checked={details.cashEnabled}
            onChange={(event) => change('cashEnabled', event.target.checked)} />Pago al asistir, solo cuando la seña es $0</label>
          <h2>Plazos de retención</h2>
          <label className="admin-field">Horas para pagar por Mercado Pago o presentar transferencia
            <input type="number" required min="1" step="1" value={details.paymentHoldHours}
              onChange={(event) => change('paymentHoldHours', event.target.value === '' ? '' : Number(event.target.value))} />
          </label>
          <label className="admin-field">Horas para aprobar reservas sin anticipo o con pago al asistir
            <input type="number" required min="1" step="1" value={details.approvalHoldHours}
              onChange={(event) => change('approvalHoldHours', event.target.value === '' ? '' : Number(event.target.value))} />
          </label>
          <p>El vencimiento nunca supera el inicio del turno. Las reservas existentes conservan sus condiciones.</p>
          <h2>Cuentas para transferencias</h2>
          <p>El cliente puede elegir cualquiera de estas cuentas al reservar. Los importes se expresan en pesos uruguayos.</p>
          {details.accounts.map((account, index) => <fieldset key={index}>
            <legend>Cuenta {index + 1}</legend>
            {FIELDS.map(([key, label, maxLength]) => <label key={key} className="admin-field">{label}
              <input required maxLength={maxLength} value={account[key] || ''}
                onChange={(event) => changeAccount(index, key, event.target.value)} />
            </label>)}
            <label className="admin-field">Instrucciones adicionales
              <textarea rows={3} maxLength={1000} value={account.instructions || ''}
                onChange={(event) => changeAccount(index, 'instructions', event.target.value)} />
            </label>
            <Button variant="secondary" onClick={() => change('accounts', details.accounts.filter((_, position) => position !== index))}>Quitar cuenta {index + 1}</Button>
          </fieldset>)}
          <Button variant="secondary" onClick={() => change('accounts', [...details.accounts, emptyAccount()])}>Agregar cuenta</Button>
          {details.transferEnabled && details.accounts.length === 0 && <p role="alert">Agregá una cuenta para recibir transferencias.</p>}
        </fieldset>
        <div className="admin-actions admin-actions--end">
          <Button type="submit" disabled={saving || (details.transferEnabled && !details.accounts.length)}>{saving ? 'Guardando…' : 'Guardar configuración'}</Button>
        </div>
      </form>}
      {message && !message.ok && <p role="alert" className="admin-alert">{message.text}</p>}
      <Toast message={message?.ok ? message.text : ''} onDismiss={() => setMessage(null)} />
      <p className="admin-muted">
        Los comprobantes que suben los clientes se revisan en <Link to="/admin/pendientes">Pendientes</Link>.
      </p>
    </section>
  );
}

export default function AdminPaymentsPage() {
  const { role } = useAuth();
  if (role !== 'ADMIN') {
    return <section className="admin-page">
      <PageHeading title="Acceso restringido" description="Solo la administración puede configurar los pagos." />
    </section>;
  }
  return <PaymentsContent />;
}
