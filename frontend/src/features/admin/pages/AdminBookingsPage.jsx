import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { listProfessionals } from '../../../api/professionalsApi.js';
import { getStaffAgenda } from '../../../api/bookingsApi.js';
import useApi from '../../../hooks/useApi.js';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import StaffAgendaWeek from '../components/StaffAgendaWeek.jsx';
import StaffBookingRegistrationDialog from '../components/StaffBookingRegistrationDialog.jsx';
import StaffBookingDetail from '../components/StaffBookingDetail.jsx';
import StatusBadge from '../components/StatusBadge.jsx';
import FilterChips from '../components/FilterChips.jsx';
import Toast from '../components/Toast.jsx';
import { statusLabel, statusTone } from '../bookingUtils.js';
import { bookingTiming, businessDateTime, dateLabel, dayKey, monday, range, statusText } from '../staffAgendaUtils.js';
import { addDays } from '../../../utils/dates.js';
import '../../../styles/booking.css';

const WEEK_STATUSES = ['CONFIRMED', 'PENDING_PAYMENT', 'PENDING_TRANSFER_VALIDATION', 'PENDING_CASH_APPROVAL',
  'PENDING_ADMIN_APPROVAL', 'PENDING_ATTENDANCE_CONFIRMATION', 'ATTENDED', 'NO_SHOW'];
const HISTORY_STATUSES = [...WEEK_STATUSES, 'EXPIRED', 'CASH_REJECTED', 'PAYMENT_REJECTED',
  'CANCELLED_BY_CLIENT', 'CANCELLED_BY_BUSINESS'];
/** Mensaje después de registrar, cancelar o reprogramar: éxito en un Toast, problemas en un aviso fijo. */
function resultMessage(result) {
  if (result.registered) return { ok: true, text: 'Reserva registrada y confirmada.' };
  if (result.cancelled) {
    const refund = result.current.refundAmount > 0 ? ' Quedó una devolución pendiente.' : '';
    return result.noticeQueued ? { ok: true, text: 'La reserva fue cancelada.' + refund }
      : { ok: false, text: 'La reserva fue cancelada.' + refund + ' El aviso quedó pendiente de un teléfono de contacto.' };
  }
  return result.noticeQueued ? { ok: true, text: 'La reserva fue reprogramada.' }
    : { ok: false, text: 'La reserva fue reprogramada, pero no se pudo registrar el aviso al cliente.' };
}

export default function AdminBookingsPage() {
  const { role, permissions } = useAuth();
  const isAdmin = role === 'ADMIN';
  const canRegister = isAdmin || (role === 'COLLABORATOR' && permissions?.includes('MANAGE_AGENDA'));
  const [registering, setRegistering] = useState(false);
  const [now, setNow] = useState(businessDateTime);
  const currentWeek = monday(dayKey(now));
  const [week, setWeek] = useState(currentWeek);
  const [historyFrom, setHistoryFrom] = useState(currentWeek);
  const [historyThrough, setHistoryThrough] = useState(addDays(currentWeek, 6));
  const [history, setHistory] = useState(false);
  const [showAvailability, setShowAvailability] = useState(false);
  const [professionalId, setProfessionalId] = useState('');
  const [serviceId, setServiceId] = useState('');
  const [status, setStatus] = useState('');
  const [selected, setSelected] = useState(null);
  const [result, setResult] = useState(null);
  // Día que se abre en el celular después de registrar o reprogramar una reserva.
  const [focusHint, setFocusHint] = useState(null);
  const { data: professionals, error: professionalsError } = useApi(listProfessionals, { enabled: isAdmin });
  const from = history ? historyFrom : week;
  const through = history ? historyThrough : addDays(week, 6);
  const validPeriod = Boolean(from && through && from <= through && through <= addDays(from, 30));
  const load = useCallback(async (signal) => {
    const snapshot = await getStaffAgenda({ from, through, professionalId, serviceId, status, history }, signal);
    return { ...snapshot, history, professionalId };
  }, [from, through, professionalId, serviceId, status, history]);
  const { data, error, loading, reload } = useApi(load, { enabled: validPeriod, keepData: true });
  const sameScope = data?.history === history && data.professionalId === professionalId;
  const validationError = !validPeriod || error?.status === 422 || error?.status === 400;
  const snapshot = sameScope && (!error || validationError) ? data : null;
  const services = data?.professionalId === professionalId ? data.services : [];

  useEffect(() => {
    const timer = setInterval(() => setNow(businessDateTime()), 1000);
    return () => clearInterval(timer);
  }, []);

  useEffect(() => {
    const expiresAt = Date.parse(data?.nextHoldExpiry);
    if (!validPeriod || error || !Number.isFinite(expiresAt)) return undefined;
    const delay = Math.max(0, expiresAt - Date.now());
    const timer = setTimeout(reload, Math.min(delay + 100, 2147483647));
    return () => clearTimeout(timer);
  }, [data, error, reload, validPeriod]);

  function onRegistered(booking) {
    setWeek(monday(dayKey(booking.startsAt)));
    setFocusHint(dayKey(booking.startsAt));
    setHistory(false);
    setProfessionalId('');
    setServiceId('');
    setStatus('');
    setResult({ registered: true, booking });
    setRegistering(false);
    reload();
  }

  function onSaved(updated) {
    if (!history && !updated.cancelled) {
      setWeek(monday(dayKey(updated.booking.startsAt)));
      setFocusHint(dayKey(updated.booking.startsAt));
    }
    setResult(updated);
    setSelected(null);
    reload();
  }

  function changeView(showHistory) {
    if (showHistory === history) return;
    if (showHistory) {
      setHistoryFrom(week);
      setHistoryThrough(addDays(week, 6));
    } else {
      if (validPeriod) setWeek(monday(historyFrom));
      if (!WEEK_STATUSES.includes(status)) setStatus('');
    }
    setHistory(showHistory);
  }

  const message = result && resultMessage(result);
  const activeFilters = (serviceId ? 1 : 0) + (status ? 1 : 0);

  return <section className="admin-page booking-page">
    <div className="admin-page-header">
      <PageHeading title={isAdmin ? 'Agenda' : 'Mis turnos'}
        description={isAdmin ? 'Turnos, bloqueos y horarios libres del centro, en hora de Uruguay.'
          : 'Tus turnos, bloqueos y horarios libres, en hora de Uruguay.'} />
      {canRegister && <button type="button" className="button button--primary"
        onClick={() => { setResult(null); setRegistering(true); }}>
        <Icon name="plus" size={18} /> Registrar reserva
      </button>}
    </div>
    <div className="agenda-toolbar">
      <div className="segmented" role="group" aria-label="Vista">
        <button type="button" aria-pressed={!history} onClick={() => changeView(false)}>Semana</button>
        <button type="button" aria-pressed={history} onClick={() => changeView(true)}>Historial</button>
      </div>
    </div>
    {isAdmin && professionals?.length > 1 && <FilterChips label="Profesional" value={professionalId}
      onChange={(id) => { setProfessionalId(id); setServiceId(''); }}
      options={[{ value: '', label: 'Todas' },
        ...professionals.map((professional) => ({ value: professional.id, label: professional.name }))]} />}
    {/* Servicio y estado se usan poco: quedan plegados para no ocupar la pantalla del celular. */}
    <details className="agenda-filters" open={activeFilters > 0 || undefined}>
      <summary>Más filtros{activeFilters > 0 && <span className="filter-chip__count">{activeFilters}</span>}</summary>
      <div className="agenda-filters__fields">
        <label className="admin-field">Servicio
          <select value={serviceId} onChange={(event) => setServiceId(event.target.value)}>
            <option value="">Todos los servicios</option>
            {services.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
          </select>
        </label>
        <label className="admin-field">Estado de la reserva
          <select value={status} onChange={(event) => setStatus(event.target.value)}>
            <option value="">Todos los estados</option>
            {(history ? HISTORY_STATUSES : WEEK_STATUSES).map((value) =>
              <option key={value} value={value}>
                {value === 'PENDING_PAYMENT' ? 'Pendiente de pago o comprobante' : statusLabel({ status: value })}
              </option>)}
          </select>
        </label>
        {activeFilters > 0 && <button type="button" className="button button--ghost"
          onClick={() => { setServiceId(''); setStatus(''); }}>Quitar filtros</button>}
      </div>
    </details>
    {professionalsError && <p role="alert" className="admin-alert">No pudimos cargar los profesionales.</p>}
    <div className="admin-section">
      <div className="agenda-toolbar">
        {history ? <>
          <div className="agenda-period">
            <label className="admin-field">Desde
              <input type="date" value={historyFrom} onChange={(event) => setHistoryFrom(event.target.value)} />
            </label>
            <label className="admin-field">Hasta
              <input type="date" value={historyThrough} onChange={(event) => setHistoryThrough(event.target.value)} />
            </label>
          </div>
        </> : <>
          <div className="agenda-week-nav">
            <h2 aria-live="polite">{dateLabel(week)} al {dateLabel(through)}</h2>
            <button type="button" className="icon-button" aria-label="Semana anterior"
              onClick={() => setWeek(addDays(week, -7))}><Icon name="chevronLeft" size={18} /></button>
            <button type="button" className="icon-button" aria-label="Semana siguiente"
              onClick={() => setWeek(addDays(week, 7))}><Icon name="chevronRight" size={18} /></button>
          </div>
          <div className="agenda-week-tools">
            {week !== currentWeek && <button type="button" className="button button--secondary"
              onClick={() => setWeek(currentWeek)}>Ir a esta semana</button>}
            <label className="agenda-jump">
              <span className="sr-only">Ir a una fecha</span>
              <Icon name="calendar" size={18} />
              <input type="date" aria-label="Ir a una fecha" value={week}
                onChange={(event) => event.target.value && setWeek(monday(event.target.value))} />
            </label>
            <label className="agenda-availability-toggle">
              <input type="checkbox" role="switch" checked={showAvailability}
                onChange={(event) => setShowAvailability(event.target.checked)} />
              Ver horarios libres
            </label>
          </div>
        </>}
      </div>
      {validationError && <p role="alert" className="admin-alert">
        {validPeriod ? error.message : 'Elegí un período ordenado de hasta 31 días.'}
        {snapshot && ' Se muestra la última consulta válida.'}
      </p>}
      {error && !validationError && <div role="alert" className="admin-alert">
        <p>No pudimos cargar la agenda.</p>
        <button className="button button--secondary" type="button" onClick={reload}>Reintentar</button>
      </div>}
      {validPeriod && loading && <p role="status">Cargando agenda…</p>}
      {snapshot && (!loading || validationError) && (history
        ? <div className="booking-list">
          {snapshot.bookings.length === 0 && <p className="admin-empty">No hay reservas para este período y filtros.</p>}
          {snapshot.bookings.map((entry) => {
            const { booking } = entry;
            const timing = bookingTiming(entry, now);
            return <article className="booking-list-item" key={booking.bookingId}>
              <div>
                <h3>{booking.clientName}</h3>
                <p>{booking.serviceName}</p>
                <p>{booking.professionalName} · {dateLabel(booking.startsAt)} · {range(booking)}</p>
                <StatusBadge tone={statusTone({ status: entry.status })}>{statusText(entry)}</StatusBadge>
                {timing && <p className="agenda-slot__timing">{timing}</p>}
              </div>
              <button className="button button--secondary" type="button" onClick={() => setSelected(entry)}>
                Ver<span className="sr-only"> detalle de {booking.clientName}</span>
              </button>
            </article>;
          })}
        </div>
        : <StaffAgendaWeek key={snapshot.from + (focusHint ?? '')} initialDay={focusHint} snapshot={snapshot} now={now} onSelect={setSelected}
          showProfessional={isAdmin && !professionalId} showAvailability={showAvailability} />)}
    </div>
    <Toast message={message?.ok ? message.text : ''} onDismiss={() => setResult(null)} />
    {message && !message.ok && <p role="alert" className="admin-alert">{message.text}</p>}
    {registering && <StaffBookingRegistrationDialog onClose={() => setRegistering(false)}
      onRefresh={reload} onSaved={onRegistered} />}
    {selected && <StaffBookingDetail key={selected.booking.bookingId} entry={selected} now={now} onChanged={reload}
      onClose={() => setSelected(null)} onSaved={onSaved} />}
  </section>;
}
