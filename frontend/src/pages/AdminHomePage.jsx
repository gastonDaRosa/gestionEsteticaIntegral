import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';
import { getStaffBookings } from '../api/bookingsApi.js';
import {
  capitalize,
  deadlineLabel,
  formatRange,
  isActive,
  isSameDay,
  needsAction,
  sortByStart,
  statusLabel,
  statusTone,
} from '../admin/bookingUtils.js';
import { formatLongDate, formatTime } from '../utils/dates.js';
import Icon from '../components/ui/Icon.jsx';
import StatusBadge from '../components/admin/StatusBadge.jsx';

function PendingAlert({ pending }) {
  if (pending.length === 0) {
    return <p className="admin-empty">No hay turnos esperando tu aprobación.</p>;
  }
  const soonest = pending
    .filter((item) => item.heldUntil)
    .sort((a, b) => new Date(a.heldUntil) - new Date(b.heldUntil))[0];
  return (
    <Link to="/admin/pendientes" className="today-alert">
      <span className="today-alert__count" aria-hidden="true">{pending.length}</span>
      <span className="today-alert__copy">
        <strong>{pending.length === 1 ? 'Turno por aprobar' : 'Turnos por aprobar'}</strong>
        <span className="sr-only">: {pending.length}. </span>
        {soonest && <span className="today-alert__deadline">El primero: {deadlineLabel(soonest.heldUntil).toLowerCase()}</span>}
      </span>
      <span className="today-alert__go" aria-hidden="true"><Icon name="chevronRight" size={18} /></span>
    </Link>
  );
}

function NextBooking({ item, showProfessional, now }) {
  const inProgress = new Date(item.startsAt).getTime() <= now;
  return (
    <section className="admin-card today-next" aria-labelledby="next-booking">
      <div className="admin-section__header">
        <h2 id="next-booking" className="today-next__label">{inProgress ? 'Ahora' : 'Próximo turno'}</h2>
        <span className="admin-muted">{formatRange(item)}</span>
      </div>
      <div>
        <p><strong>{item.clientName}</strong></p>
        <p className="admin-muted">{item.serviceName}{showProfessional ? ` · con ${item.professionalName}` : ''}</p>
      </div>
      <StatusBadge tone={statusTone(item)}>{statusLabel(item)}</StatusBadge>
    </section>
  );
}

export default function AdminHomePage() {
  const { role, profile } = useAuth();
  const isAdmin = role === 'ADMIN';
  const [bookings, setBookings] = useState(null);
  const [error, setError] = useState('');
  const [attempt, setAttempt] = useState(0);
  const now = Date.now();

  useEffect(() => {
    const controller = new AbortController();
    setError('');
    getStaffBookings(null, controller.signal)
      .then((data) => { if (!controller.signal.aborted) setBookings(Array.isArray(data) ? data : []); })
      .catch((cause) => {
        if (!controller.signal.aborted) setError(cause.message || 'No pudimos cargar los turnos de hoy.');
      });
    return () => controller.abort();
  }, [attempt]);

  const today = sortByStart((bookings ?? []).filter((item) => isActive(item) && isSameDay(item.startsAt, now)));
  const pending = (bookings ?? []).filter((item) => needsAction(item, isAdmin));
  const next = today.find((item) => new Date(item.endsAt || item.startsAt).getTime() > now);
  const rest = today.filter((item) => item !== next);
  const showProfessional = isAdmin && new Set(today.map((item) => item.professionalId)).size > 1;

  return (
    <section className="admin-page" aria-busy={bookings === null && !error}>
      <div>
        <p className="admin-eyebrow">{capitalize(formatLongDate(now))}</p>
        <div className="page-heading">
          <h1>{profile?.firstName ? `Hola, ${profile.firstName}` : 'Hoy'}</h1>
        </div>
      </div>
      {error && <div role="alert" className="admin-alert">
        <p>{error}</p>
        <button type="button" className="button button--secondary" onClick={() => setAttempt((value) => value + 1)}>
          Reintentar
        </button>
      </div>}
      {bookings === null && !error && <p role="status">Cargando tu día…</p>}
      {bookings && <div className="today-grid">
        <div className="admin-section">
          <PendingAlert pending={pending} />
          {next && <NextBooking item={next} showProfessional={showProfessional} now={now} />}
        </div>
        <section className="admin-section" aria-labelledby="today-list">
          <div className="admin-section__header">
            <h2 id="today-list">{next ? 'Resto del día' : 'Turnos de hoy'}</h2>
            <Link to="/admin/turnos">Ver agenda</Link>
          </div>
          {today.length === 0 && <p className="admin-empty">No hay turnos para hoy.</p>}
          {today.length > 0 && rest.length === 0 && <p className="admin-empty">No hay más turnos hoy.</p>}
          {rest.length > 0 && <ul className="admin-list">
            {rest.map((item) => (
              <li key={item.bookingId} className="admin-list__row">
                <span className="admin-list__time">{formatTime(item.startsAt)}</span>
                <span className="admin-list__main">
                  <strong>{item.clientName}</strong>
                  <span className="admin-muted">
                    {item.serviceName}{showProfessional ? ` · ${item.professionalName}` : ''}
                  </span>
                </span>
                <StatusBadge tone={statusTone(item)}>{statusLabel(item)}</StatusBadge>
              </li>
            ))}
          </ul>}
        </section>
      </div>}
    </section>
  );
}
