import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { getPaymentSettings, savePaymentSettings } from '../../../api/bookingsApi.js';
import useApi from '../../../hooks/useApi.js';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import Button from '../../../components/ui/Button.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import Toast from '../components/Toast.jsx';
import LeaveGuardDialog from '../components/LeaveGuardDialog.jsx';

const FIELDS = [
  ['bankName', 'Banco', 120],
  ['accountHolder', 'Titular', 150],
  ['accountType', 'Tipo de cuenta', 80],
  ['accountNumber', 'Número de cuenta', 100],
  ['currency', 'Moneda', 20],
];

const METHODS = [
  ['transferEnabled', 'Transferencia bancaria', 'La clienta sube el comprobante y lo revisás en Pendientes.'],
  ['mercadoPagoEnabled', 'Mercado Pago', 'Pago en línea; el turno se confirma solo al acreditarse.'],
  ['cashEnabled', 'Pago al asistir', 'Solo en servicios con seña de $0. La solicitud requiere tu aprobación.'],
];

const emptyAccount = () => ({
  bankName: '', accountHolder: '', accountType: '', accountNumber: '', currency: 'UYU', instructions: '',
});

/** Interruptor con título y explicación, para opciones de sí o no del panel. */
function SwitchRow({ id, label, hint, checked, disabled, onChange }) {
  return (
    <label className="admin-switch">
      <span className="admin-switch__text">
        <strong>{label}</strong>
        <small id={id + '-hint'}>{hint}</small>
      </span>
      <input type="checkbox" role="switch" aria-label={label} aria-describedby={id + '-hint'}
        checked={checked} disabled={disabled}
        onChange={(event) => onChange(event.target.checked)} />
    </label>
  );
}

function PaymentsContent() {
  const { data: details, error: loadFailure, setData: setDetails, reload } = useApi(getPaymentSettings);
  const [conflict, setConflict] = useState(false);
  const [message, setMessage] = useState(null);
  const [saving, setSaving] = useState(false);
  // Última versión guardada, para saber si hay cambios y mostrar la barra de guardado solo entonces.
  const [saved, setSaved] = useState(null);
  useEffect(() => { if (details && !saved) setSaved(details); }, [details, saved]);
  const dirty = Boolean(details && saved) && JSON.stringify(details) !== JSON.stringify(saved);
  const loadError = conflict ? 'La configuración cambió mientras la editabas. Recargala y revisá los valores antes de guardar.'
    : loadFailure ? 'No pudimos cargar la configuración de pagos.' : '';

  async function save(event) {
    event.preventDefault();
    setSaving(true);
    setMessage(null);
    try {
      const next = await savePaymentSettings(details);
      setDetails(next);
      setSaved(next);
      setMessage({ ok: true, text: 'Configuración de pagos guardada.' });
    } catch (error) {
      if (error.status === 409) setConflict(true);
      else setMessage({ ok: false, text: error.message || 'No pudimos guardar la configuración de pagos.' });
    } finally {
      setSaving(false);
    }
  }

  function retry() {
    setConflict(false);
    setSaved(null);
    reload();
  }

  const change = (key, value) => setDetails((current) => ({ ...current, [key]: value }));
  const changeAccount = (index, key, value) => setDetails((current) => ({
    ...current,
    accounts: current.accounts.map((account, position) => (position === index ? { ...account, [key]: value } : account)),
  }));
  const hours = (value) => (value === '' ? '' : Number(value));
  const missingAccount = details?.transferEnabled && details.accounts.length === 0;

  return (
    <section className="admin-page">
      <PageHeading title="Configuración de pagos"
        description="Medios de pago, plazos y cuentas bancarias. Valen para todos los servicios." />
      {loadError && <div className="admin-callout admin-callout--error" role="alert">
        <span className="admin-callout__icon"><Icon name="alert" size={20} /></span>
        <p>{loadError}</p>
        <Button variant="secondary" onClick={retry}>Recargar</Button>
      </div>}
      {!details && !loadError && <p role="status" className="admin-muted">Cargando configuración…</p>}
      {details && !conflict && <form className="admin-payments" onSubmit={save} aria-label="Configuración de pagos">
        <fieldset className="admin-card admin-section" disabled={saving}>
          <legend className="admin-section__legend">Medios de pago</legend>
          <div className="admin-switch-list">
            {METHODS.map(([key, label, hint]) => (
              <SwitchRow key={key} id={'payments-' + key} label={label} hint={hint} checked={details[key]}
                disabled={key === 'mercadoPagoEnabled' && !details.mercadoPagoAvailable && !details.mercadoPagoEnabled}
                onChange={(value) => change(key, value)} />
            ))}
          </div>
          {!details.mercadoPagoAvailable && <p className="admin-warning">
            Mercado Pago no tiene credenciales cargadas en el servidor, así que todavía no se puede habilitar.</p>}
        </fieldset>

        <fieldset className="admin-card admin-section" disabled={saving}>
          <legend className="admin-section__legend">Plazos para reservar</legend>
          <div className="admin-payments__hours">
            <label className="admin-field">Para pagar o subir el comprobante
              <span className="admin-input-unit">
                <input type="number" required min="1" step="1" inputMode="numeric" value={details.paymentHoldHours}
                  onChange={(event) => change('paymentHoldHours', hours(event.target.value))} />
                <span>horas</span>
              </span>
            </label>
            <label className="admin-field">Para aprobar solicitudes sin anticipo
              <span className="admin-input-unit">
                <input type="number" required min="1" step="1" inputMode="numeric" value={details.approvalHoldHours}
                  onChange={(event) => change('approvalHoldHours', hours(event.target.value))} />
                <span>horas</span>
              </span>
            </label>
          </div>
          <p className="admin-warning">Mientras corre el plazo, el horario queda reservado. Nunca vence después del
            inicio del turno, y las reservas ya hechas conservan el plazo que tenían.</p>
        </fieldset>

        <fieldset className="admin-card admin-section" disabled={saving}>
          <legend className="admin-section__legend">Cuentas para transferir</legend>
          <p className="admin-muted">La clienta elige a cuál transferir. Solo se aceptan cuentas en pesos uruguayos.</p>
          {details.accounts.map((account, index) => (
            <fieldset className="admin-account-card" key={account.id || 'new-' + index}>
              <legend>{index === 0 ? 'Cuenta principal' : 'Cuenta ' + (index + 1)}</legend>
              <button type="button" className="icon-button admin-account-card__remove"
                aria-label={'Quitar cuenta ' + (index + 1)}
                onClick={() => change('accounts', details.accounts.filter((_, position) => position !== index))}>
                <Icon name="close" size={18} />
              </button>
              <div className="admin-account-card__fields">
                {FIELDS.map(([key, label, maxLength]) => (
                  <label key={key} className="admin-field">{label}
                    <input required maxLength={maxLength} value={account[key] || ''}
                      onChange={(event) => changeAccount(index, key, event.target.value)} />
                  </label>
                ))}
                <label className="admin-field admin-account-card__wide">Instrucciones adicionales
                  <textarea rows={2} maxLength={1000} value={account.instructions || ''}
                    onChange={(event) => changeAccount(index, 'instructions', event.target.value)} />
                </label>
              </div>
            </fieldset>
          ))}
          <Button variant="secondary" onClick={() => change('accounts', [...details.accounts, emptyAccount()])}>
            <Icon name="plus" size={18} /> Agregar cuenta
          </Button>
          {missingAccount && <p className="admin-warning" role="alert">
            <strong>Agregá una cuenta</strong> o apagá la transferencia para poder guardar.</p>}
        </fieldset>

        <div className={`save-bar${dirty ? ' save-bar--floating' : ''}`}>
          <span className="save-bar__status" aria-live="polite">{dirty ? 'Tenés cambios sin guardar' : 'Todo guardado'}</span>
          <Button variant="secondary" disabled={!dirty || saving} onClick={() => setDetails(saved)}>Descartar</Button>
          <Button type="submit" disabled={saving || missingAccount || !dirty}>
            {saving ? 'Guardando…' : 'Guardar configuración'}
          </Button>
        </div>
      </form>}
      {message && !message.ok && <p role="alert" className="admin-alert">{message.text}</p>}
      <Toast message={message?.ok ? message.text : ''} onDismiss={() => setMessage(null)} />
      <LeaveGuardDialog dirty={dirty && !saving} />
      <p className="admin-muted">
        La seña de cada servicio se ajusta en <Link to="/admin/servicios">Servicios</Link>. Los comprobantes
        se revisan en <Link to="/admin/pendientes">Pendientes</Link>.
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
