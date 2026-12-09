import { Link } from 'react-router-dom';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { getLatePaymentIncidents, getStaffBookings } from '../../../api/bookingsApi.js';
import { getBookingRefunds } from '../../../api/bookingCancellationApi.js';
import { getPaymentContinuations } from '../../../api/paymentProcessingApi.js';
import useApi from '../../../hooks/useApi.js';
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
} from '../bookingUtils.js';
import { formatLongDate, formatTime } from '../../../utils/dates.js';
import Icon from '../../../components/ui/Icon.jsx';
import StatusBadge from '../components/StatusBadge.jsx';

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

/** Lo que espera a la administradora fuera de las aprobaciones: pagos por revisar y devoluciones. */
function OtherPending({ payments, refunds }) {
  if (!payments && !refunds) return null;
  return <ul className="today-other" aria-label="Otros pendientes">
    {payments > 0 && <li><Link to="/admin/pendientes?ver=PAYMENTS">
      <span className="today-other__count">{payments}</span>
      {payments === 1 ? 'Pago por revisar' : 'Pagos por revisar'}
      <Icon name="chevronRight" size={16} /></Link></li>}
    {refunds > 0 && <li><Link to="/admin/pendientes?ver=REFUNDS">
      <span className="today-other__count">{refunds}</span>
      {refunds === 1 ? 'Devolución pendiente' : 'Devoluciones pendientes'}
      <Icon name="chevronRight" size={16} /></Link></li>}
  </ul>;
}

const countOf = (value) => (Array.isArray(value) ? value.length : 0);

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

const loadAllBookings = (signal) => getStaffBookings(null, signal);
const loadContinuations = (signal) => getPaymentContinuations(0, signal);

export default function AdminHomePage() {
  const { role, profile } = useAuth();
  const isAdmin = role === 'ADMIN';
  const { data, error: loadError, reload } = useApi(loadAllBookings, { keepData: true });
  const bookings = data && (Array.isArray(data) ? data : []);
  const error = loadError ? loadError.message || 'No pudimos cargar los turnos de hoy.' : '';
  const now = Date.now();
  // Solo la administradora ve pagos y devoluciones; si alguna consulta falla, ese aviso no se muestra.
  const continuations = useApi(loadContinuations, { enabled: isAdmin });
  const incidents = useApi(getLatePaymentIncidents, { enabled: isAdmin });
  const refunds = useApi(getBookingRefunds, { enabled: isAdmin });
  const otherPayments = countOf(continuations.data) + countOf(incidents.data);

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
        <button type="button" className="button button--secondary" onClick={reload}>
          Reintentar
        </button>
      </div>}
      {bookings === null && !error && <p role="status">Cargando tu día…</p>}
      {bookings && <div className="today-grid">
        <div className="admin-section">
          <PendingAlert pending={pending} />
          {isAdmin && <OtherPending payments={otherPayments} refunds={countOf(refunds.data)} />}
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
