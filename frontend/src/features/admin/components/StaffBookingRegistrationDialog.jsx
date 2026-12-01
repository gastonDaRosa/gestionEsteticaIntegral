import { useCallback, useEffect, useId, useMemo, useState } from 'react';
import {
  createBookingClient, listBookingOfferings, listBookingStarts, previewStaffBooking,
  registerStaffBooking, searchBookingClients,
} from '../../../api/staffBookingRegistrationApi.js';
import useApi from '../../../hooks/useApi.js';
import { slotKey } from '../../booking/availability.js';
import useDaysAvailability from '../../booking/hooks/useDaysAvailability.js';
import DayStrip from '../../catalog/components/DayStrip.jsx';
import SlotPicker from '../../catalog/components/SlotPicker.jsx';
import { addDays, businessDate, longAppointment } from '../../../utils/dates.js';
import { formatMoney } from '../../../utils/money.js';
import Dialog from './Dialog.jsx';

const blankClient = { firstName: '', lastName: '', phone: '', email: '', identityDocument: '' };
const STEPS = { SEARCH: 1, CREATE: 1, SLOT: 2, REVIEW: 3 };
const STEP_NAMES = { SEARCH: 'Cliente', CREATE: 'Cliente nuevo', SLOT: 'Día y hora', REVIEW: 'Confirmar' };
// Misma tira de días que la reserva de la clienta y la reprogramación: una semana por página, desde hoy.
const DAYS_PER_PAGE = 7;
const MAX_DAYS_AHEAD = 365;

/**
 * Día y hora libres de un servicio con su profesional. Se monta de nuevo (key) al cambiar de servicio
 * o cuando el horario elegido se ocupó, para no mostrar horarios viejos.
 */
function SlotChooser({ offering, selected, onSelect, disabled }) {
  const [offset, setOffset] = useState(0);
  const [chosenDate, setChosenDate] = useState(null);
  const dates = useMemo(() => Array.from({ length: DAYS_PER_PAGE },
    (_, index) => addDays(businessDate(), offset + index)), [offset]);
  // La API devuelve inicios; se les da la forma de los horarios del catálogo para reusar SlotPicker.
  const fetchDay = useCallback((date, signal) => listBookingStarts(offering.id, date, signal)
    .then((starts) => starts.map((startsAt) => ({
      professionalServiceId: offering.id, professionalName: offering.professionalName, startsAt,
    }))), [offering.id, offering.professionalName]);
  const { days, retry } = useDaysAvailability(offering.id, dates, { fetchDay });
  const countFor = (date) => days[date]?.slots.length || 0;
  const activeDate = dates.includes(chosenDate) ? chosenDate
    : dates.find((date) => days[date]?.status === 'ready' && countFor(date) > 0) || dates[0];
  const activeDay = days[activeDate];

  function changePage(step) {
    setOffset((value) => Math.min(Math.max(value + step * DAYS_PER_PAGE, 0), MAX_DAYS_AHEAD));
    setChosenDate(null);
    onSelect(null);
  }

  return <div className="reschedule-picker">
    <DayStrip dates={dates} days={days} selected={activeDate} countFor={countFor}
      onSelect={(date) => { setChosenDate(date); onSelect(null); }}
      onPrevious={() => changePage(-1)} onNext={() => changePage(1)}
      canGoBack={offset > 0} canGoForward={offset + DAYS_PER_PAGE <= MAX_DAYS_AHEAD} />
    {(!activeDay || activeDay.status === 'loading') && <p role="status" className="admin-muted">Consultando horarios…</p>}
    {activeDay?.status === 'error' && <div className="admin-alert">
      <p role="alert">No pudimos consultar la disponibilidad.</p>
      <button type="button" className="button button--secondary" onClick={retry}>Reintentar</button>
    </div>}
    {activeDay?.status === 'ready' && (activeDay.slots.length
      ? <SlotPicker slots={activeDay.slots} selectedKey={selected ? slotKey(selected) : null}
        onSelect={onSelect} disabled={disabled} />
      : <p className="admin-muted">No hay horarios disponibles ese día.</p>)}
  </div>;
}

/**
 * Registrar una reserva en nombre de un cliente (CU29), por ejemplo cuando llama o pasa por el local.
 * Tres pasos: elegir o crear el cliente, elegir servicio, día y hora, y revisar el resumen.
 */
/** Espera a que se deje de escribir para no buscar en cada tecla (igual que Usuarios). */
const SEARCH_DELAY_MS = 300;
const MIN_SEARCH_LENGTH = 2;

export default function StaffBookingRegistrationDialog({ onClose, onSaved, onRefresh }) {
  const formId = useId();
  const [step, setStep] = useState('SEARCH');
  const [query, setQuery] = useState('');
  const [term, setTerm] = useState('');
  const [form, setForm] = useState(blankClient);
  const [client, setClient] = useState(null);
  const [newClient, setNewClient] = useState(false);
  const [offeringId, setOfferingId] = useState('');
  const [slot, setSlot] = useState(null);
  // Cambia cuando un horario se ocupó, para volver a pedir los horarios del servicio elegido.
  const [slotsVersion, setSlotsVersion] = useState(0);
  const [preview, setPreview] = useState(null);
  const [requestKey, setRequestKey] = useState(null);
  const [cashReceived, setCashReceived] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  const offerings = useApi(listBookingOfferings, { enabled: step === 'SLOT' });
  // Busca mientras se escribe; el botón Buscar sigue disponible y busca sin esperar.
  useEffect(() => {
    const timer = setTimeout(() => setTerm(query.trim()), SEARCH_DELAY_MS);
    return () => clearTimeout(timer);
  }, [query]);
  const loadClients = useCallback((signal) => searchBookingClients(term, signal), [term]);
  const clientSearch = useApi(loadClients,
    { enabled: step === 'SEARCH' && term.length >= MIN_SEARCH_LENGTH, keepData: true });
  const matches = step === 'SEARCH' && term.length >= MIN_SEARCH_LENGTH && query.trim().length >= MIN_SEARCH_LENGTH
    ? clientSearch.data : null;
  const searchError = step === 'SEARCH' && term.length >= MIN_SEARCH_LENGTH && clientSearch.error
    ? clientSearch.error.message || 'No pudimos buscar clientes. Reintentá.' : '';
  const offering = offerings.data?.find((item) => item.id === offeringId);
  const startsAt = slot?.startsAt ?? '';
  const requiresCash = Number(preview?.requiredPayment) > 0;
  const dirty = Boolean(client || query.trim() || Object.values(form).some((value) => value.trim()));

  function go(next) {
    setError('');
    setStep(next);
  }

  function selectClient(value, created) {
    setClient(value);
    setNewClient(created);
    go('SLOT');
  }

  async function submit(event) {
    event.preventDefault();
    if (busy || !canSubmit) return;
    if (step === 'SEARCH') {
      setError('');
      if (term === query.trim()) clientSearch.reload();
      else setTerm(query.trim());
      return;
    }
    setBusy(true);
    setError('');
    try {
      if (step === 'CREATE') {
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
        setTerm(form.email.trim() || form.phone.trim());
        setStep('SEARCH');
      }
      if (['SLOT_UNAVAILABLE', 'SLOT_RESTRICTED', 'AGENDA_NOT_CONFIGURED', 'PAYMENT_CONDITIONS_CHANGED'].includes(cause.code)) {
        setSlot(null);
        setSlotsVersion((value) => value + 1);
        setStep('SLOT');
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

  const canSubmit = step === 'SEARCH' ? query.trim().length >= MIN_SEARCH_LENGTH
    : step === 'CREATE' ? Boolean(form.firstName.trim() && (form.phone.trim() || form.email.trim()))
    : step === 'SLOT' ? Boolean(offeringId && startsAt)
    : !requiresCash || cashReceived;
  const labels = { SEARCH: 'Buscar', CREATE: 'Guardar cliente', SLOT: 'Revisar reserva', REVIEW: 'Confirmar reserva' };

  return <Dialog title="Registrar reserva" onClose={onClose} busy={busy} dirty={dirty} variant="fullscreen"
    footerLayout="split" description={`Paso ${STEPS[step]} de 3 · ${STEP_NAMES[step]}`}
    footer={<>
      {step !== 'SEARCH' && <button type="button" className="button button--secondary" disabled={busy}
        onClick={() => go(step === 'REVIEW' ? 'SLOT' : 'SEARCH')}>Volver</button>}
      <button type="submit" form={formId} className="button button--primary" disabled={!canSubmit || busy}>
        {step === 'SEARCH' && clientSearch.loading && term.length >= MIN_SEARCH_LENGTH ? 'Buscando…'
          : busy ? 'Guardando…' : labels[step]}
      </button>
    </>}>
    {(error || searchError) && <p role="alert" className="admin-alert">{error || searchError}</p>}
    {newClient && (step === 'SLOT' || step === 'REVIEW') &&
      <p role="status" className="admin-muted">El cliente ya está guardado. La reserva se registra al confirmar.</p>}
    <form id={formId} onSubmit={submit} className="staff-booking-form">
      {step === 'SEARCH' && <>
        <label className="admin-field">Buscar cliente por nombre, teléfono o correo
          <input type="search" data-autofocus value={query} maxLength={254} disabled={busy} autoComplete="off"
            onChange={(event) => { setQuery(event.target.value); setError(''); }} />
        </label>
        {matches && <>
          {matches.length === 0 && <p className="admin-muted">No encontramos a nadie con esos datos.</p>}
          {matches.length > 0 && <ul className="staff-client-results" aria-label="Clientes encontrados">{matches.map((match) =>
            <li key={match.id}><button type="button" className="staff-client-result" disabled={busy}
              aria-label={[match.name, match.phone, match.email].filter(Boolean).join(' · ')}
              onClick={() => selectClient(match, false)}>
              <strong>{match.name}</strong>
              <span>{[match.phone, match.email].filter(Boolean).join(' · ')}</span>
            </button></li>)}</ul>}
          <button type="button" className="button button--secondary" disabled={busy}
            onClick={() => go('CREATE')}>Registrar un cliente nuevo</button>
        </>}
      </>}
      {step === 'CREATE' && <>
        <p className="admin-muted">Con un teléfono o un correo alcanza. Se puede agendar aunque no tenga cuenta en la web.</p>
        <div className="staff-booking-fields">
          {[
            ['firstName', 'Nombre', 'text', 100, 'given-name'], ['lastName', 'Apellido', 'text', 100, 'family-name'],
            ['phone', 'Teléfono', 'tel', 32, 'tel'], ['email', 'Correo', 'email', 254, 'email'],
          ].map(([key, label, type, length, autoComplete]) => <label key={key} className="admin-field">{label}
            <input type={type} maxLength={length} value={form[key]} disabled={busy} required={key === 'firstName'}
              autoComplete={autoComplete} data-autofocus={key === 'firstName' || undefined}
              onChange={(event) => setForm({ ...form, [key]: event.target.value })} />
          </label>)}
          <label className="admin-field">
            <span>Cédula de identidad <small>Opcional</small></span>
            <input inputMode="numeric" maxLength={11} value={form.identityDocument} disabled={busy} autoComplete="off"
              pattern="[0-9][0-9.\s\-]{5,9}[0-9]" placeholder="1.234.567-8"
              title="Ingresá la cédula con 7 u 8 números, por ejemplo 1.234.567-8"
              onChange={(event) => setForm({ ...form, identityDocument: event.target.value })} />
          </label>
        </div>
      </>}
      {step === 'SLOT' && <>
        <p className="staff-booking-client"><span>Cliente</span><strong>{client.name}</strong></p>
        <label className="admin-field">Servicio y profesional
          <select value={offeringId} disabled={busy || offerings.loading}
            onChange={(event) => { setOfferingId(event.target.value); setSlot(null); setError(''); }}>
            <option value="">Elegí un servicio</option>
            {offerings.data?.map((item) => <option key={item.id} value={item.id}>
              {item.serviceName} · {item.professionalName}
            </option>)}
          </select>
        </label>
        {offerings.data?.length === 0 && <p className="admin-muted">No hay servicios habilitados para reservar.</p>}
        {offerings.error && <div className="admin-alert">
          <p role="alert">No pudimos cargar los servicios.</p>
          <button type="button" className="button button--secondary" onClick={offerings.reload}>Reintentar</button>
        </div>}
        {offering && <SlotChooser key={offering.id + ':' + slotsVersion} offering={offering}
          selected={slot} onSelect={setSlot} disabled={busy} />}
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
        </label> : <p className="admin-muted">La reserva queda confirmada sin cobro registrado.</p>}
      </>}
    </form>
  </Dialog>;
}
