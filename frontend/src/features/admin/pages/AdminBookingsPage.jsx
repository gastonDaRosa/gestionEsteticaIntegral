import { useCallback, useEffect, useState } from 'react';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { listProfessionals } from '../../../api/professionalsApi.js';
import { getLatePaymentIncidents, getStaffAgenda } from '../../../api/bookingsApi.js';
import { bookingReference } from '../../booking/bookingState.js';
import useApi from '../../../hooks/useApi.js';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import StaffAgendaWeek from '../components/StaffAgendaWeek.jsx';
import StaffBookingRegistrationDialog from '../components/StaffBookingRegistrationDialog.jsx';
import StaffBookingDetail from '../components/StaffBookingDetail.jsx';
import StatusBadge from '../components/StatusBadge.jsx';
import { statusLabel, statusTone } from '../bookingUtils.js';
import { bookingTiming, businessDateTime, dateLabel, dayKey, monday, range, statusText } from '../staffAgendaUtils.js';
import { addDays } from '../../../utils/dates.js';
import '../../../styles/booking.css';

const WEEK_STATUSES = ['CONFIRMED', 'PENDING_PAYMENT', 'PENDING_TRANSFER_VALIDATION', 'PENDING_CASH_APPROVAL',
  'PENDING_ADMIN_APPROVAL', 'PENDING_ATTENDANCE_CONFIRMATION', 'ATTENDED', 'NO_SHOW'];
const HISTORY_STATUSES = [...WEEK_STATUSES, 'EXPIRED', 'CASH_REJECTED', 'PAYMENT_REJECTED',
  'CANCELLED_BY_CLIENT', 'CANCELLED_BY_BUSINESS'];
export default function AdminBookingsPage() {
  const { role, permissions } = useAuth();
  const isAdmin = role === 'ADMIN';
  const canRegister = isAdmin || (role === 'COLLABORATOR' && permissions?.includes('MANAGE_AGENDA'));
  const [registering, setRegistering] = useState(false);
  const [registered, setRegistered] = useState(false);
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
  const { data: professionals, error: professionalsError } = useApi(listProfessionals, { enabled: isAdmin });
  const { data: incidents, error: incidentsError } = useApi(getLatePaymentIncidents, { enabled: isAdmin });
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
    setHistory(false);
    setProfessionalId('');
    setServiceId('');
    setStatus('');
    setResult(null);
    setRegistered(true);
    setRegistering(false);
    reload();
  }

  function onSaved(updated) {
    setRegistered(false);
    if (!history && !updated.cancelled) setWeek(monday(dayKey(updated.booking.startsAt)));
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

  return <section className="admin-page booking-page">
    <PageHeading title={isAdmin ? 'Agenda' : 'Mis turnos profesionales'}
      description="Consultá horarios, bloqueos y reservas en hora de Uruguay." />
    <div className="agenda-toolbar">
      {canRegister && <button type="button" className="button button--primary"
        onClick={() => setRegistering(true)}>Registrar reserva</button>}
      <div className="segmented" role="group" aria-label="Vista">
        <button type="button" aria-pressed={!history} onClick={() => changeView(false)}>Semana</button>
        <button type="button" aria-pressed={history} onClick={() => changeView(true)}>Historial</button>
      </div>
      {isAdmin && <label className="booking-professional-filter">Profesional
        <select value={professionalId} onChange={(event) => { setProfessionalId(event.target.value); setServiceId(''); }}>
          <option value="">Todos los profesionales</option>
          {professionals?.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
        </select>
      </label>}
      <label className="booking-professional-filter">Servicio
        <select value={serviceId} onChange={(event) => setServiceId(event.target.value)}>
          <option value="">Todos los servicios</option>
          {services.map(({ id, name }) => <option key={id} value={id}>{name}</option>)}
        </select>
      </label>
      <label className="booking-professional-filter">Estado de la reserva
        <select value={status} onChange={(event) => setStatus(event.target.value)}>
          <option value="">Todos los estados</option>
          {(history ? HISTORY_STATUSES : WEEK_STATUSES).map((value) =>
            <option key={value} value={value}>
              {value === 'PENDING_PAYMENT' ? 'Pendiente de pago o comprobante' : statusLabel({ status: value })}
            </option>)}
        </select>
      </label>
    </div>
    {isAdmin && incidents?.length > 0 && <section className="admin-section" aria-label="Pagos tardíos por resolver">
      <h2>Pagos tardíos por resolver</h2>
      {incidents.map((incident) => <p key={incident.id}>
        {incident.clientName} · {incident.serviceName} · ${Number(incident.amount).toLocaleString('es-UY')}
        {incident.clientPhone && <> · Contacto {incident.clientPhone}</>}
        {' · '}{incident.reason} (reserva <span className="mono">{bookingReference(incident.bookingId)}</span>)
      </p>)}
    </section>}
    {incidentsError && <p role="alert" className="admin-alert">No pudimos cargar las incidencias de pago.</p>}
    {professionalsError && <p role="alert" className="admin-alert">No pudimos cargar los profesionales.</p>}
    <div className="admin-section">
      <div className="agenda-toolbar">
        {history ? <>
          <label className="booking-professional-filter">Desde
            <input type="date" value={historyFrom} onChange={(event) => setHistoryFrom(event.target.value)} />
          </label>
          <label className="booking-professional-filter">Hasta
            <input type="date" value={historyThrough} onChange={(event) => setHistoryThrough(event.target.value)} />
          </label>
        </> : <>
          <div className="agenda-week-nav">
            <h2 aria-live="polite">{dateLabel(week)} al {dateLabel(through)}</h2>
            <button type="button" className="icon-button" aria-label="Semana anterior"
              onClick={() => setWeek(addDays(week, -7))}><Icon name="chevronLeft" size={18} /></button>
            <button type="button" className="icon-button" aria-label="Semana siguiente"
              onClick={() => setWeek(addDays(week, 7))}><Icon name="chevronRight" size={18} /></button>
          </div>
          <label className="booking-professional-filter">Ir a una fecha
            <input type="date" value={week} onChange={(event) => event.target.value && setWeek(monday(event.target.value))} />
          </label>
          {week !== currentWeek && <button type="button" className="button button--secondary"
            onClick={() => setWeek(currentWeek)}>Ir a esta semana</button>}
          <label className="agenda-availability-toggle">
            <input type="checkbox" checked={showAvailability}
              onChange={(event) => setShowAvailability(event.target.checked)} />
            Mostrar horarios disponibles
          </label>
        </>}
      </div>
      {validationError && <p role="alert" className="admin-alert">
        {validPeriod ? error.message : 'Elegí un período ordenado de hasta 31 días.'}
        {snapshot && ' Se muestra la última consulta válida.'}
      </p>}
      {error && !validationError && <div className="admin-alert">
        <p role="alert">No pudimos cargar la agenda.</p>
        <button className="button button--secondary" type="button" onClick={reload}>Reintentar</button>
      </div>}
      {validPeriod && loading && <p role="status">Cargando agenda…</p>}
      {snapshot && (!loading || validationError) && (history
        ? <div className="booking-list">
          {snapshot.bookings.length === 0 && <p>No hay reservas para este período y filtros.</p>}
          {snapshot.bookings.map((entry) => {
            const { booking } = entry;
            const timing = bookingTiming(entry, now);
            return <article className="booking-list-item" key={booking.bookingId}>
              <div>
                <h3>{booking.clientName} · {booking.serviceName}</h3>
                <p>{booking.professionalName} · {dateLabel(booking.startsAt)} · {range(booking)}</p>
                <StatusBadge tone={statusTone({ status: entry.status })}>{statusText(entry)}</StatusBadge>
                {timing && <p className="agenda-slot__timing">{timing}</p>}
              </div>
              <button className="button button--secondary" type="button" onClick={() => setSelected(entry)}>
                Ver detalle<span className="sr-only"> de {booking.clientName}</span>
              </button>
            </article>;
          })}
        </div>
        : <StaffAgendaWeek snapshot={snapshot} now={now} onSelect={setSelected}
          showProfessional={isAdmin && !professionalId} showAvailability={showAvailability} />)}
    </div>
    {registered && <p role="status" className="admin-alert">Reserva registrada y confirmada.</p>}
    {registering && <StaffBookingRegistrationDialog onClose={() => setRegistering(false)}
      onRefresh={reload} onSaved={onRegistered} />}
    {result && <p role={result.noticeQueued ? 'status' : 'alert'} className="admin-alert">
      {result.cancelled
        ? <>La reserva fue cancelada.{result.current.refundAmount > 0 && ' Quedó una devolución pendiente.'}
          {!result.noticeQueued && ' El aviso quedó pendiente de un teléfono de contacto.'}</>
        : result.noticeQueued ? 'La reserva fue reprogramada.' : 'La reserva fue reprogramada, pero no se pudo registrar el aviso al cliente.'}
    </p>}
    {selected && <StaffBookingDetail key={selected.booking.bookingId} entry={selected} now={now} onChanged={reload}
      onClose={() => setSelected(null)} onSaved={onSaved} />}
  </section>;
}
