import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';
import { getBankTransferSettings, saveBankTransferSettings } from '../api/bookingsApi.js';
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

  useEffect(() => {
    const controller = new AbortController();
    getBankTransferSettings(controller.signal).then(setDetails).catch(() => {
      if (!controller.signal.aborted) setLoadError('No pudimos cargar la configuración bancaria.');
    });
    return () => controller.abort();
  }, []);

  async function save(event) {
    event.preventDefault();
    setSaving(true);
    setMessage(null);
    try {
      setDetails(await saveBankTransferSettings(details));
      setMessage({ ok: true, text: 'Datos de transferencia guardados.' });
    } catch (error) {
      setMessage({ ok: false, text: error.message || 'No pudimos guardar los datos bancarios.' });
    } finally {
      setSaving(false);
    }
  }

  const change = (key, value) => setDetails((current) => ({ ...current, [key]: value }));

  return (
    <section className="admin-page">
      <PageHeading title="Pagos"
        description="Datos de la cuenta que ven los clientes cuando eligen pagar por transferencia." />
      {loadError && <p role="alert" className="admin-alert">{loadError}</p>}
      {!details && !loadError && <p role="status">Cargando datos bancarios…</p>}
      {details && <form className="admin-card admin-section" onSubmit={save} aria-label="Datos de transferencia">
        <h2>Datos de transferencia</h2>
        {FIELDS.map(([key, label, maxLength]) => (
          <label key={key} className="admin-field">{label}
            <input required maxLength={maxLength} value={details[key] || ''}
              onChange={(event) => change(key, event.target.value)} />
          </label>
        ))}
        <label className="admin-field">Instrucciones adicionales
          <textarea rows={3} maxLength={1000} value={details.instructions || ''}
            onChange={(event) => change('instructions', event.target.value)} />
        </label>
        <div className="admin-actions admin-actions--end">
          <Button type="submit" disabled={saving}>{saving ? 'Guardando…' : 'Guardar datos bancarios'}</Button>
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
