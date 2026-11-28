import { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { listProfessionals } from '../../../api/professionalsApi.js';
import { getAgenda } from '../../../api/agendaApi.js';
import { getLatePaymentIncidents, getStaffBookings } from '../../../api/bookingsApi.js';
import { bookingReference } from '../../booking/bookingState.js';
import useApi from '../../../hooks/useApi.js';
import StaffPendingBookings from '../components/StaffPendingBookings.jsx';
import StaffBookingRegistrationDialog from '../components/StaffBookingRegistrationDialog.jsx';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import StaffBookingCancellationDialog from '../components/StaffBookingCancellationDialog.jsx';
import BookingRescheduleDialog from '../components/BookingRescheduleDialog.jsx';
import TransferProofButtons from '../components/TransferProofButtons.jsx';
import TransferProofDialog from '../components/TransferProofDialog.jsx';
import Dialog from '../components/Dialog.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import StatusBadge from '../components/StatusBadge.jsx';
import {
  addDays,
  capitalize,
  deadlineLabel,
  formatRange,
  isActive,
  isSameDay,
  needsAction,
  paymentLabel,
  sortByStart,
  startOfWeek,
  statusLabel,
  statusTone,
} from '../bookingUtils.js';
import { formatLongDate, formatTime } from '../../../utils/dates.js';
import '../../../styles/booking.css';

const dayName = new Intl.DateTimeFormat('es-UY', { weekday: 'long', day: 'numeric' });
const dayMonth = new Intl.DateTimeFormat('es-UY', { day: 'numeric', month: 'long' });

function weekTitle(start) {
  const end = addDays(start, 6);
  return start.getMonth() === end.getMonth()
    ? `${start.getDate()} al ${dayMonth.format(end)}`
    : `${dayMonth.format(start)} al ${dayMonth.format(end)}`;
}

function BookingDetail({ item, isAdmin, onClose, onReschedule, onCancel, onViewProof }) {
  const pending = ['PENDING_ADMIN_APPROVAL', 'PENDING_PAYMENT', 'PENDING_CASH_APPROVAL', 'PENDING_TRANSFER_VALIDATION'].includes(item.status);
  const deadline = pending ? deadlineLabel(item.heldUntil) : null;
  const canCancel = pending || item.status === 'CONFIRMED';
  return (
    <Dialog title={item.clientName} onClose={onClose}
      footer={(item.proofs?.length > 0 || canCancel || needsAction(item, isAdmin)) && <>
        {canCancel && <button className="button button--danger" type="button" onClick={onCancel}>Cancelar reserva</button>}
        {item.proofs?.length > 0 && <TransferProofButtons item={item} onView={onViewProof} />}
        {item.status === 'CONFIRMED'
          ? <button className="button button--primary" type="button" onClick={onReschedule}>Reprogramar</button>
          : needsAction(item, isAdmin)
          ? <Link className="button button--primary" to="/admin/pendientes">Resolver en Pendientes</Link>
          : null}
      </>}>
      <StatusBadge tone={statusTone(item)}>{statusLabel(item)}</StatusBadge>
      <dl className="admin-summary">
        <div><dt>Servicio</dt><dd>{item.serviceName}</dd></div>
        <div><dt>Día</dt><dd>{capitalize(formatLongDate(item.startsAt))}</dd></div>
        <div><dt>Horario</dt><dd>{formatRange(item)}</dd></div>
        <div><dt>Profesional</dt><dd>{item.professionalName}</dd></div>
        <div><dt>Pago</dt><dd>{paymentLabel(item.paymentMethod)}</dd></div>
        <div><dt>Reserva</dt><dd className="mono">{bookingReference(item.bookingId)}</dd></div>
        {deadline && <div><dt>Plazo</dt><dd>{deadline}</dd></div>}
      </dl>
    </Dialog>
  );
}

/** Fecha local en formato YYYY-MM-DD, como guarda la agenda las jornadas especiales. */
function localDateKey(date) {
  return [date.getFullYear(), String(date.getMonth() + 1).padStart(2, '0'), String(date.getDate()).padStart(2, '0')].join('-');
}

/** Días con Jornada Especial. Si la agenda no se puede leer, la semana se muestra igual, sin marcarlos. */
function useSpecialDays() {
  const [dates, setDates] = useState(() => new Set());
  useEffect(() => {
    let active = true;
    getAgenda().then((snapshot) => {
      if (active) setDates(new Set((snapshot?.definition?.specialDays ?? []).map((day) => day.date)));
    }).catch(() => {});
    return () => { active = false; };
  }, []);
  return dates;
}

function WeekView({ professionalId, isAdmin, initialDate, refresh }) {
  const specialDays = useSpecialDays();
  const [weekStart, setWeekStart] = useState(() => startOfWeek(initialDate ? new Date(initialDate) : new Date()));
  const [selected, setSelected] = useState(null);
  const [rescheduling, setRescheduling] = useState(false);
  const [cancelling, setCancelling] = useState(false);
  const [viewingProof, setViewingProof] = useState(null);
  const [result, setResult] = useState(null);
  const loadBookings = useCallback((signal) => getStaffBookings(professionalId, signal), [professionalId]);
  const { data, error: loadError, reload, setData } = useApi(loadBookings, { keepData: true });
  const previousRefresh = useRef(refresh);
  useEffect(() => {
    if (previousRefresh.current !== refresh) reload();
    previousRefresh.current = refresh;
  }, [refresh, reload]);
  const bookings = data && (Array.isArray(data) ? data : []);
  const error = loadError ? loadError.message || 'No pudimos cargar la agenda.' : '';

  const days = Array.from({ length: 7 }, (_, index) => addDays(weekStart, index));
  const active = sortByStart((bookings ?? []).filter(isActive));
  const showProfessional = isAdmin && !professionalId;
  const isCurrentWeek = isSameDay(weekStart, startOfWeek(new Date()));

  return (
    <div className="admin-section">
      <div className="agenda-toolbar">
        <div className="agenda-week-nav">
          <h2 aria-live="polite">{weekTitle(weekStart)}</h2>
          <button type="button" className="icon-button" aria-label="Semana anterior"
            onClick={() => setWeekStart((current) => addDays(current, -7))}>
            <Icon name="chevronLeft" size={18} />
          </button>
          <button type="button" className="icon-button" aria-label="Semana siguiente"
            onClick={() => setWeekStart((current) => addDays(current, 7))}>
            <Icon name="chevronRight" size={18} />
          </button>
        </div>
        {!isCurrentWeek && <button type="button" className="button button--secondary"
          onClick={() => setWeekStart(startOfWeek(new Date()))}>Ir a esta semana</button>}
      </div>
      {error && <p role="alert" className="admin-alert">{error}</p>}
      {bookings === null && !error && <p role="status">Cargando agenda…</p>}
      {bookings && <ol className="week-grid" aria-label={`Semana del ${weekTitle(weekStart)}`}>
        {days.map((day) => {
          const items = active.filter((item) => isSameDay(item.startsAt, day));
          const today = isSameDay(day, new Date());
          const special = specialDays.has(localDateKey(day));
          return (
            <li key={day.toISOString()}
              className={`week-day${today ? ' week-day--today' : ''}${special ? ' week-day--special' : ''}`}>
              <h3>
                {dayName.format(day)}
                {(today || special) && <span className="week-day__tags">
                  {today && <span className="week-day__today">Hoy</span>}
                  {special && <span className="week-day__special" title="Jornada Especial">
                    <span aria-hidden="true">JE</span><span className="sr-only">Jornada Especial</span>
                  </span>}
                </span>}
              </h3>
              {items.length === 0 ? <p className="week-day__empty">Sin turnos</p> : <ul>
                {items.map((item) => (
                  <li key={item.bookingId}>
                    <button type="button" className={`agenda-slot agenda-slot--${statusTone(item)}`}
                      onClick={() => setSelected(item)}>
                      <strong>{formatTime(item.startsAt)} {item.clientName}</strong>
                      <span>{item.serviceName}{showProfessional ? ` · ${item.professionalName}` : ''}</span>
                      <span className="sr-only">. {statusLabel(item)}</span>
                    </button>
                  </li>
                ))}
              </ul>}
            </li>
          );
        })}
      </ol>}
      {bookings && <ul className="agenda-legend" aria-label="Referencias de color">
        <li><span className="agenda-slot--success" />Confirmado</li>
        <li><span className="agenda-slot--warning" />Esperando pago o aprobación</li>
        <li><span className="agenda-slot--neutral" />Atendido o cerrado</li>
      </ul>}
      {result && <p role={result.noticeQueued ? 'status' : 'alert'} className="admin-alert">
        {result.cancelled
          ? <>La reserva fue cancelada.{result.current.refundAmount > 0 && ' Quedó una devolución pendiente.'}
            {!result.noticeQueued && ' El aviso quedó pendiente de un teléfono de contacto.'}</>
          : result.noticeQueued ? 'La reserva fue reprogramada.' : 'La reserva fue reprogramada, pero no se pudo registrar el aviso al cliente.'}
      </p>}
      {selected && !rescheduling && !cancelling && !viewingProof && <BookingDetail item={selected} isAdmin={isAdmin}
        onCancel={() => { setResult(null); setCancelling(true); }}
        onClose={() => setSelected(null)} onReschedule={() => { setResult(null); setRescheduling(true); }}
        onViewProof={(proof, index, total) => setViewingProof({ item: selected, proof, index, total })} />}
      {/* Al cerrar el comprobante se vuelve al detalle del turno. */}
      {viewingProof && <TransferProofDialog {...viewingProof} onClose={() => setViewingProof(null)} />}
      {selected && cancelling && <StaffBookingCancellationDialog bookingId={selected.bookingId}
        onClose={() => { setCancelling(false); reload(); }}
        onCurrent={(current) => setSelected(current)}
        onSaved={(updated) => {
          setData((current) => current?.map((item) =>
            item.bookingId === updated.current.booking.bookingId ? updated.current.booking : item) ?? []);
          setResult(updated);
          setCancelling(false);
          setSelected(null);
          reload();
        }} />}
      {selected && rescheduling && <BookingRescheduleDialog item={selected}
        onClose={() => { setRescheduling(false); setSelected(null); reload(); }}
        onSaved={(updated) => {
          setData((current) => current?.map((item) =>
            item.bookingId === updated.booking.bookingId ? updated.booking : item) ?? []);
          setWeekStart(startOfWeek(new Date(updated.booking.startsAt)));
          setResult(updated);
          setRescheduling(false);
          setSelected(null);
          reload();
        }} />}
    </div>
  );
}

export default function AdminBookingsPage() {
  const { role, permissions } = useAuth();
  const isAdmin = role === 'ADMIN';
  const canRegister = isAdmin || role === 'COLLABORATOR' && permissions?.includes('MANAGE_AGENDA');
  const [registering, setRegistering] = useState(false);
  const [registration, setRegistration] = useState(null);
  const [refresh, setRefresh] = useState(0);
  const [selectedId, setSelectedId] = useState('');
  const [view, setView] = useState('WEEK');
  // Filtro por profesional e incidencias de pago: solo para la administradora.
  const { data: professionals, error: professionalsError } = useApi(listProfessionals, { enabled: isAdmin });
  const { data: incidentData, error: incidentsError } = useApi(getLatePaymentIncidents, { enabled: isAdmin });
  const incidents = incidentData ?? [];
  const error = incidentsError ? 'No pudimos cargar las incidencias de pago.'
    : professionalsError ? 'No pudimos cargar los profesionales.' : '';

  const professionalId = isAdmin ? selectedId || null : null;

  return <section className="admin-page booking-page">
    <PageHeading title={isAdmin ? 'Agenda' : 'Mis turnos profesionales'}
      description={isAdmin
        ? 'Turnos de la semana e historial completo de reservas.'
        : 'Tus turnos de la semana y el historial de tus reservas.'} />
    <div className="agenda-toolbar">
      {canRegister && <button type="button" className="button button--primary"
        onClick={() => setRegistering(true)}>Registrar reserva</button>}
      <div className="segmented" role="group" aria-label="Vista">
        <button type="button" aria-pressed={view === 'WEEK'} onClick={() => setView('WEEK')}>Semana</button>
        <button type="button" aria-pressed={view === 'HISTORY'} onClick={() => setView('HISTORY')}>Historial</button>
      </div>
      {isAdmin && <label className="booking-professional-filter">Profesional
        <select value={selectedId} onChange={(event) => setSelectedId(event.target.value)}>
          <option value="">Todos los profesionales</option>
          {professionals?.map((professional) => <option key={professional.id} value={professional.id}>
            {professional.name}
          </option>)}
        </select>
      </label>}
    </div>
    {isAdmin && incidents.length > 0 && <section className="admin-section" aria-label="Pagos tardíos por resolver">
      <h2>Pagos tardíos por resolver</h2>
      {incidents.map((incident) => <p key={incident.id}>
        {incident.clientName} · {incident.serviceName} · ${Number(incident.amount).toLocaleString('es-UY')}
        {incident.clientPhone && <> · Contacto: {incident.clientPhone}</>}
        {' · '}{incident.reason} (reserva <span className="mono">{bookingReference(incident.bookingId)}</span>)
      </p>)}
    </section>}
    {error && <p role="alert" className="admin-alert">{error}</p>}
    {registration && <p role="status" className="admin-alert">Reserva registrada y confirmada.</p>}
    {view === 'WEEK'
      ? <WeekView key={`${professionalId ?? 'all'}-${registration?.bookingId ?? ''}`}
        initialDate={registration?.startsAt} professionalId={professionalId} isAdmin={isAdmin} refresh={refresh} />
      : <StaffPendingBookings key={refresh} professionalId={professionalId} canReviewTransfers={isAdmin} initialFilter="UPCOMING" />}
    {registering && <StaffBookingRegistrationDialog onClose={() => setRegistering(false)}
      onRefresh={() => setRefresh((current) => current + 1)} onSaved={(result) => {
        setRegistration(result);
        setSelectedId('');
        setView('WEEK');
        setRegistering(false);
      }} />}
  </section>;
}
