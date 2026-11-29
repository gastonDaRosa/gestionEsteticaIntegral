import { useCallback, useMemo, useState } from 'react';
import { getRescheduleOptions, rescheduleStaffBooking } from '../../../api/bookingsApi.js';
import { slotKey } from '../../booking/availability.js';
import useDaysAvailability from '../../booking/hooks/useDaysAvailability.js';
import DayStrip from '../../catalog/components/DayStrip.jsx';
import SlotPicker from '../../catalog/components/SlotPicker.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import { addDays, businessDate, shortAppointment } from '../../../utils/dates.js';
import Dialog from './Dialog.jsx';

// Misma tira de días y horarios que usa la clienta: una semana por página, desde hoy.
const DAYS_PER_PAGE = 7;
const MAX_DAYS_AHEAD = 365;

function pageDates(offset) {
  return Array.from({ length: DAYS_PER_PAGE }, (_, index) => addDays(businessDate(), offset + index));
}

/** Página de la tira que contiene la fecha del turno, para abrir en esa semana. */
function initialOffset(startsAt) {
  const today = businessDate();
  const date = startsAt.slice(0, 10);
  if (date <= today) return 0;
  const days = Math.round((Date.parse(date) - Date.parse(today)) / 86400000);
  return Math.min(Math.floor(days / DAYS_PER_PAGE) * DAYS_PER_PAGE, MAX_DAYS_AHEAD);
}

/** Antes y después, en una línea: "mar 1 dic · 10:00 → jue 3 dic · 15:30". */
function ChangeSummary({ from, to }) {
  return <p className="reschedule-change">
    <span className="reschedule-change__old">{shortAppointment(from)}</span>
    <Icon name="chevronRight" size={18} />
    <strong>{to ? shortAppointment(to) : 'Elegí un horario'}</strong>
  </p>;
}

export default function BookingRescheduleDialog({ item, onClose, onSaved }) {
  const [offset, setOffset] = useState(() => initialOffset(item.startsAt));
  const [chosenDate, setChosenDate] = useState(() => item.startsAt.slice(0, 10));
  const [selection, setSelection] = useState(null);
  const [summary, setSummary] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  // Las opciones llegan como inicios; se les da la forma de los horarios del catálogo para reusar SlotPicker.
  const fetchDay = useCallback((date, signal) => getRescheduleOptions(item.bookingId, date, signal)
    .then((options) => options.starts.map((startsAt) => ({
      professionalServiceId: item.bookingId, professionalName: item.professionalName, startsAt,
    }))), [item.bookingId, item.professionalName]);
  const dates = useMemo(() => pageDates(offset), [offset]);
  const { days, retry, refresh } = useDaysAvailability(item.bookingId, dates, { fetchDay });

  const countFor = (date) => days[date]?.slots.length || 0;
  const activeDate = dates.includes(chosenDate) ? chosenDate
    : dates.find((date) => days[date]?.status === 'ready' && countFor(date) > 0) || dates[0];
  const activeDay = days[activeDate];
  const current = summary?.expectedStartsAt ?? item.startsAt;

  function chooseDate(date) {
    setChosenDate(date);
    setSelection(null);
    setError('');
  }

  function changePage(step) {
    setOffset((value) => Math.min(Math.max(value + step * DAYS_PER_PAGE, 0), MAX_DAYS_AHEAD));
    setChosenDate(null);
    setSelection(null);
  }

  async function review() {
    if (busy || !selection) return;
    setBusy(true);
    setError('');
    try {
      // Se revalida el día antes del resumen: el horario pudo ocuparse mientras se elegía.
      const latest = await getRescheduleOptions(item.bookingId, activeDate);
      if (!latest.starts.includes(selection.startsAt)) {
        setSelection(null);
        setError('El horario ya no está disponible o está restringido. Elegí otro horario.');
        refresh(activeDate).catch(() => {});
        return;
      }
      setSummary({ expectedStartsAt: latest.booking.startsAt, startsAt: selection.startsAt });
    } catch (cause) {
      setError(cause.message);
      setSelection(null);
    } finally { setBusy(false); }
  }

  async function confirm() {
    if (busy || !summary) return;
    setBusy(true);
    setError('');
    try {
      onSaved(await rescheduleStaffBooking(item.bookingId, summary.expectedStartsAt, summary.startsAt));
    } catch (cause) {
      setError(cause.message);
      setSummary(null);
      setSelection(null);
      refresh(activeDate).catch(() => {});
    } finally { setBusy(false); }
  }

  return <Dialog title="Reprogramar reserva" busy={busy} onClose={onClose}
    description={`${item.clientName} · ${item.serviceName}`}
    footer={<>
      <button type="button" className="button button--secondary" disabled={busy}
        onClick={summary ? () => setSummary(null) : onClose}>{summary ? 'Volver' : 'Cancelar'}</button>
      <button type="button" className="button button--primary"
        disabled={busy || (!summary && !selection)}
        onClick={summary ? confirm : review}>{summary ? 'Confirmar reprogramación' : 'Revisar cambio'}</button>
    </>}>
    <div className="admin-dialog__body reschedule-picker">
      {error && <p role="alert" className="admin-alert">{error}</p>}
      {!summary && <>
        <DayStrip dates={dates} days={days} selected={activeDate} onSelect={chooseDate} countFor={countFor}
          onPrevious={() => changePage(-1)} onNext={() => changePage(1)}
          canGoBack={offset > 0} canGoForward={offset + DAYS_PER_PAGE <= MAX_DAYS_AHEAD} />
        {(!activeDay || activeDay.status === 'loading') && <p role="status" className="admin-muted">Consultando horarios…</p>}
        {activeDay?.status === 'error' && <div className="admin-alert">
          <p role="alert">{activeDay.error?.message || 'No pudimos consultar los horarios.'}</p>
          <button type="button" className="button button--secondary" onClick={retry}>Reintentar</button>
        </div>}
        {activeDay?.status === 'ready' && (activeDay.slots.length
          ? <SlotPicker slots={activeDay.slots} selectedKey={selection ? slotKey(selection) : null}
            onSelect={setSelection} disabled={busy} />
          : <p className="admin-muted">No hay horarios habilitados para este día.</p>)}
      </>}
      <ChangeSummary from={current} to={summary?.startsAt ?? selection?.startsAt} />
      {summary && <p className="admin-muted">Se avisa a la clienta del nuevo horario.</p>}
    </div>
  </Dialog>;
}
