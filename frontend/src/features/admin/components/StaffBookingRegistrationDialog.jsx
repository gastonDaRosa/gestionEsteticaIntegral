import { useCallback, useId, useState } from 'react';
import {
  createBookingClient, listBookingOfferings, listBookingStarts, previewStaffBooking,
  registerStaffBooking, searchBookingClients,
} from '../../../api/staffBookingRegistrationApi.js';
import useApi from '../../../hooks/useApi.js';
import { businessDate, longAppointment } from '../../../utils/dates.js';
import { formatMoney } from '../../../utils/money.js';
import Dialog from './Dialog.jsx';

const blankClient = { firstName: '', lastName: '', phone: '', email: '' };

export default function StaffBookingRegistrationDialog({ onClose, onSaved, onRefresh }) {
  const formId = useId();
  const [step, setStep] = useState('SEARCH');
  const [query, setQuery] = useState('');
  const [matches, setMatches] = useState(null);
  const [form, setForm] = useState(blankClient);
  const [client, setClient] = useState(null);
  const [newClient, setNewClient] = useState(false);
  const [offeringId, setOfferingId] = useState('');
  const [date, setDate] = useState(() => businessDate());
  const [startsAt, setStartsAt] = useState('');
  const [preview, setPreview] = useState(null);
  const [requestKey, setRequestKey] = useState(null);
  const [cashReceived, setCashReceived] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const offerings = useApi(listBookingOfferings, { enabled: step === 'SLOT' });
  const loadStarts = useCallback((signal) => listBookingStarts(offeringId, date, signal), [offeringId, date]);
  const starts = useApi(loadStarts, { enabled: step === 'SLOT' && Boolean(offeringId && date) });
  const requiresCash = Number(preview?.requiredPayment) > 0;

  function go(next) {
    setError('');
    setStep(next);
  }

  function selectClient(value, created) {
    setClient(value);
    setNewClient(created);
    go('SLOT');
  }

  function changeSlot(setValue, value) {
    setValue(value);
    setStartsAt('');
    setError('');
  }

  async function submit(event) {
    event.preventDefault();
    if (busy || !canSubmit) return;
    setBusy(true);
    setError('');
    try {
      if (step === 'SEARCH') {
        setMatches(await searchBookingClients(query.trim()));
      } else if (step === 'CREATE') {
        selectClient(await createBookingClient(Object.fromEntries(
          Object.entries(form).map(([key, value]) => [key, value.trim() || null]),
        )), true);
      } else if (step === 'SLOT') {
        setPreview(await previewStaffBooking(client.id, offeringId, startsAt));
        setCashReceived(false);
        setRequestKey(crypto.randomUUID());
        go('REVIEW');
      } else {
        const result = await registerStaffBooking({
          clientId: client.id, offeringId, startsAt, conditionsVersion: preview.conditionsVersion,
          cashReceived, requestKey,
        });
        onSaved(result);
      }
    } catch (cause) {
      if (cause.code === 'CLIENT_ALREADY_EXISTS') {
        setQuery(form.email.trim() || form.phone.trim());
        setMatches(null);
        setStep('SEARCH');
      }
      if (['SLOT_UNAVAILABLE', 'SLOT_RESTRICTED', 'AGENDA_NOT_CONFIGURED', 'PAYMENT_CONDITIONS_CHANGED'].includes(cause.code)) {
        setStartsAt('');
        setStep('SLOT');
        starts.reload();
        onRefresh?.();
      }
      const uncertain = !cause.status || cause.status >= 500;
      if (step === 'REVIEW' && uncertain) onRefresh?.();
      const fallback = step === 'REVIEW' && uncertain
        ? 'No pudimos verificar el registro del turno. Reintentá desde este resumen.'
        : cause.message || 'No pudimos completar la operación. Reintentá.';
      setError(fallback);
    } finally {
      setBusy(false);
    }
  }

  const canSubmit = step === 'SEARCH' ? query.trim().length >= 2
    : step === 'CREATE' ? Boolean(form.firstName.trim() && (form.phone.trim() || form.email.trim()))
    : step === 'SLOT' ? !starts.loading && starts.data?.includes(startsAt)
    : !requiresCash || cashReceived;
  const labels = { SEARCH: 'Buscar', CREATE: 'Guardar cliente', SLOT: 'Revisar reserva', REVIEW: 'Confirmar reserva' };

  return <Dialog title="Registrar reserva" onClose={onClose} busy={busy}
    footer={<>
      {step !== 'SEARCH' && <button type="button" className="button button--secondary" disabled={busy}
        onClick={() => go(step === 'REVIEW' ? 'SLOT' : 'SEARCH')}>Volver</button>}
      <button type="submit" form={formId} className="button button--primary" disabled={!canSubmit || busy}>
        {busy ? 'Procesando…' : labels[step]}
      </button>
    </>}>
    {error && <p role="alert" className="admin-alert">{error}</p>}
    {newClient && (step === 'SLOT' || step === 'REVIEW') &&
      <p role="status">El cliente ya está guardado. La reserva se registra al confirmar.</p>}
    <form id={formId} onSubmit={submit} className="staff-booking-form">
      {step === 'SEARCH' && <>
        <label>Buscar cliente por nombre, teléfono o correo
          <input data-autofocus value={query} maxLength={254} disabled={busy}
            onChange={(event) => { setQuery(event.target.value); setMatches(null); setError(''); }} />
        </label>
        {matches && <>
          {matches.length === 0 && <p>No encontramos clientes coincidentes.</p>}
          {matches.length > 0 && <ul aria-label="Clientes encontrados">{matches.map((match) =>
            <li key={match.id}><button type="button" className="button button--secondary" disabled={busy}
              onClick={() => selectClient(match, false)}>
              {[match.name, match.phone, match.email].filter(Boolean).join(' · ')}
            </button></li>)}</ul>}
          <button type="button" className="button button--secondary" disabled={busy}
            onClick={() => go('CREATE')}>Registrar un cliente nuevo</button>
        </>}
      </>}
      {step === 'CREATE' && <>
        <p>Ingresá un teléfono o correo. Podés agendar al cliente aunque no tenga cuenta web.</p>
        {[
          ['firstName', 'Nombre', 'text', 100], ['lastName', 'Apellido', 'text', 100],
          ['phone', 'Teléfono', 'tel', 32], ['email', 'Correo', 'email', 254],
        ].map(([key, label, type, length]) => <label key={key}>{label}
          <input type={type} maxLength={length} value={form[key]} disabled={busy} required={key === 'firstName'}
            onChange={(event) => setForm({ ...form, [key]: event.target.value })} />
        </label>)}
      </>}
      {step === 'SLOT' && <>
        <p><strong>Cliente</strong> {client.name}</p>
        <label>Servicio y profesional
          <select value={offeringId} disabled={busy || offerings.loading}
            onChange={(event) => changeSlot(setOfferingId, event.target.value)}>
            <option value="">Seleccioná un servicio</option>
            {offerings.data?.map((item) => <option key={item.id} value={item.id}>
              {item.serviceName} · {item.professionalName}
            </option>)}
          </select>
        </label>
        {offerings.data?.length === 0 && <p>No hay servicios habilitados para reservar.</p>}
        <label>Fecha
          <input type="date" min={businessDate()} value={date} disabled={busy}
            onChange={(event) => changeSlot(setDate, event.target.value)} />
        </label>
        <label>Horario disponible
          <select value={startsAt} disabled={busy || starts.loading || !starts.data?.length}
            onChange={(event) => setStartsAt(event.target.value)}>
            <option value="">{starts.loading ? 'Cargando horarios…' : 'Seleccioná un horario'}</option>
            {starts.data?.map((start) => <option key={start} value={start}>{start.slice(11, 16)}</option>)}
          </select>
        </label>
        {offeringId && date && !starts.loading && starts.data?.length === 0 && <p>No hay horarios disponibles en esa fecha.</p>}
        {(offerings.error || starts.error) && <p role="alert">
          No pudimos consultar la disponibilidad.{' '}
          <button type="button" className="button button--secondary"
            onClick={offerings.error ? offerings.reload : starts.reload}>Reintentar</button>
        </p>}
      </>}
      {step === 'REVIEW' && <>
        <dl className="admin-summary">
          <div><dt>Cliente</dt><dd>{preview.clientName}</dd></div>
          <div><dt>Servicio</dt><dd>{preview.offering.serviceName}</dd></div>
          <div><dt>Profesional</dt><dd>{preview.offering.professionalName}</dd></div>
          <div><dt>Horario (Uruguay)</dt><dd>{longAppointment(preview.startsAt)} a {preview.endsAt.slice(11, 16)}</dd></div>
          <div><dt>Precio</dt><dd>{formatMoney(preview.price)}</dd></div>
          <div><dt>Importe requerido al confirmar</dt><dd>{requiresCash ? formatMoney(preview.requiredPayment) : 'Sin anticipo'}</dd></div>
          <div><dt>Saldo para abonar</dt><dd>{formatMoney(Number(preview.price) - Number(preview.requiredPayment))}</dd></div>
          {preview.serviceConditions && <div><dt>Condiciones del servicio</dt><dd>{preview.serviceConditions}</dd></div>}
        </dl>
        {requiresCash ? <label className="staff-booking-receipt">
          <input type="checkbox" checked={cashReceived} disabled={busy}
            onChange={(event) => setCashReceived(event.target.checked)} />
          Confirmo que recibí {formatMoney(preview.requiredPayment)} en efectivo.
        </label> : <p>La reserva quedará confirmada sin cobro registrado.</p>}
      </>}
    </form>
  </Dialog>;
}
