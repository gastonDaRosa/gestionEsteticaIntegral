import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { getMyBooking, getMyRescheduleOptions, rescheduleMyBooking } from '../../../api/bookingsApi.js';
import { slotKey } from '../availability.js';
import { availableActions } from '../bookingState.js';
import useDaysAvailability from '../hooks/useDaysAvailability.js';
import RescheduleBookingDialog from '../components/RescheduleBookingDialog.jsx';
import useApi from '../../../hooks/useApi.js';
import useNow from '../../../hooks/useNow.js';
import { addDays, businessDate, longAppointment, shortAppointment } from '../../../utils/dates.js';
import Button from '../../../components/ui/Button.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import StickyActionBar from '../../../components/ui/StickyActionBar.jsx';
import DayStrip from '../../catalog/components/DayStrip.jsx';
import SlotPicker from '../../catalog/components/SlotPicker.jsx';

// Igual que al reservar: una semana por página. Hoy nunca se ofrece (CU15 E3), así que la tira
// arranca mañana.
const DAYS_PER_PAGE = 7;
const MAX_DAYS_AHEAD = 365;
// El horario nuevo ya no sirve: se ocupó, se bloqueó o dejó de estar en la grilla (CU15 E4).
const SLOT_GONE = new Set(['SLOT_UNAVAILABLE', 'SLOT_RESTRICTED', 'INVALID_RESCHEDULE_START']);

function pageDates(offset) {
  return Array.from({ length: DAYS_PER_PAGE }, (_, index) => addDays(businessDate(), 1 + offset + index));
}

function minutesBetween(start, end) {
  return Math.round((new Date(end).getTime() - new Date(start).getTime()) / 60000);
}

/** Por qué no se puede reprogramar, con las mismas palabras que el detalle del turno. */
function blockedReason(actions) {
  if (actions.rescheduleUsed) return 'Este turno ya fue reprogramado una vez. Para otro cambio, comunicate con la estética.';
  if (actions.rescheduleLate) return 'Faltan menos de 24 horas para tu turno. Para cambiarlo, comunicate con la estética.';
  return 'Este turno ya no se puede reprogramar desde la web.';
}

/**
 * Reprogramar un turno propio (CU15): misma tira de días y horarios que al reservar, con el mismo
 * tratamiento y profesional. El horario nuevo no se retiene al elegirlo: el servidor lo valida al
 * confirmar y, si se ocupó en el medio, se avisa y se actualiza el día.
 */
export default function RescheduleBookingPage() {
  const { bookingId } = useParams();
  const navigate = useNavigate();
  const now = useNow();
  const loadBooking = useCallback((signal) => getMyBooking(bookingId, signal), [bookingId]);
  const { data: booking, error: loadError } = useApi(loadBooking);
  const [offset, setOffset] = useState(0);
  const [chosenDate, setChosenDate] = useState(null);
  const [selected, setSelected] = useState(null);
  const [slotMessage, setSlotMessage] = useState('');
  const [confirming, setConfirming] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const refreshing = useRef(null);
  const detailPath = '/mis-turnos/' + bookingId;

  const actions = booking ? availableActions(booking, now) : null;
  const eligible = Boolean(actions?.reschedule);

  // Los horarios llegan como inicios; se les da la forma de los del catálogo para reusar SlotPicker.
  const fetchDay = useCallback((date, signal) => getMyRescheduleOptions(bookingId, date, signal)
    .then((starts) => starts.map((startsAt) => ({
      professionalServiceId: bookingId, professionalName: booking?.professionalName, startsAt,
    }))), [bookingId, booking?.professionalName]);
  const dates = useMemo(() => pageDates(offset), [offset]);
  const { days, retry, refresh } = useDaysAvailability(bookingId, dates, { enabled: eligible, fetchDay });

  useEffect(() => () => refreshing.current?.abort(), []);

  const countFor = (date) => days[date]?.slots.length || 0;
  const firstAvailable = dates.find((date) => days[date]?.status === 'ready' && countFor(date) > 0);
  const activeDate = chosenDate && dates.includes(chosenDate) ? chosenDate : firstAvailable || dates[0];
  const activeDay = days[activeDate];
  const slots = activeDay?.slots || [];
  // Si el servidor dice que ya no se puede (409 o 422), su mensaje manda sobre lo que calculó el front.
  const refusal = dates.map((date) => days[date]?.error).find((cause) => cause?.status === 409 || cause?.status === 422);
  const anyDayFailed = !refusal && dates.some((date) => days[date]?.status === 'error');

  function chooseDate(date) {
    setChosenDate(date);
    setSelected(null);
    setSlotMessage('');
  }

  function changePage(step) {
    setOffset((value) => Math.min(Math.max(value + step * DAYS_PER_PAGE, 0), MAX_DAYS_AHEAD));
    setChosenDate(null);
    setSelected(null);
    setSlotMessage('');
  }

  async function slotGone(code) {
    const date = selected.startsAt.slice(0, 10);
    setConfirming(false);
    setSelected(null);
    setSlotMessage(code === 'INVALID_RESCHEDULE_START'
      ? 'Ese horario ya no está disponible. Elegí otro.' : 'Ese horario se acaba de ocupar. Elegí otro.');
    const controller = new AbortController();
    refreshing.current = controller;
    await refresh(date, controller.signal).catch(() => {
      if (!controller.signal.aborted) setSlotMessage('Ese horario se acaba de ocupar. Actualizá los horarios para ver los libres.');
    });
  }

  async function confirm() {
    setBusy(true);
    setError('');
    try {
      const result = await rescheduleMyBooking(bookingId, booking.startsAt, selected.startsAt);
      navigate(detailPath, { replace: true, state: { rescheduled: { noticeQueued: result.noticeQueued } } });
    } catch (cause) {
      setBusy(false);
      if (SLOT_GONE.has(cause.code)) {
        await slotGone(cause.code);
      } else if (cause.status === 409 || cause.status === 422 || cause.status === 404) {
        // Cambió la reserva (otra pestaña, el panel o el reloj): el detalle muestra el estado real.
        navigate(detailPath, { replace: true, state: { rescheduleError: cause.message
          || 'No pudimos reprogramar el turno. Revisá su estado actual.' } });
      } else {
        setError(cause.message || 'No pudimos reprogramar el turno. Intentá nuevamente.');
      }
    }
  }

  const back = <Link className="back-link" to={detailPath}><Icon name="chevronLeft" size={16} />Tu turno</Link>;

  if (loadError) {
    return <section className="container page-section client-page">
      {back}
      <div className="notice notice--error" role="alert">{loadError.status === 404
        ? 'No encontramos esta reserva en tu cuenta.' : 'No pudimos cargar esta reserva.'}</div>
    </section>;
  }
  if (!booking) {
    return <section className="container page-section client-page">
      {back}
      <p role="status">Cargando reserva…</p>
    </section>;
  }

  const blocked = !eligible || refusal;
  return <section className="container page-section client-page client-page--wide">
    {back}
    <PageHeading title="Reprogramar turno" description="Elegí otro día y horario. El tratamiento y quien te atiende no cambian." />
    <div className="split-layout">
      <section className="summary-card split-layout__aside" aria-labelledby="current-title">
        <span className="section-label" id="current-title">Turno actual</span>
        <p className="summary-card__service">{booking.serviceName}</p>
        <p className="summary-card__when">{longAppointment(booking.startsAt)}</p>
        <p className="summary-card__meta">con {booking.professionalName}
          {' · '}{minutesBetween(booking.startsAt, booking.endsAt)} minutos</p>
        <p className="fine-print client-reschedule__rule">Podés reprogramarlo una sola vez desde la web.
          Tu turno actual se mantiene hasta que confirmes el cambio.</p>
      </section>

      <div className="split-layout__main">
        {blocked ? (
          <div className="notice notice--warning" role="alert">
            <p>{refusal?.message || blockedReason(actions)}</p>
            <div className="notice__actions">
              <Button to={detailPath} variant="secondary">Volver a tu turno</Button>
            </div>
          </div>
        ) : <>
          <section className="booking-step" aria-labelledby="schedule-title">
            <h2 id="schedule-title" className="visually-hidden">Elegí el nuevo día y horario</h2>
            <DayStrip dates={dates} days={days} selected={activeDate} onSelect={chooseDate}
              countFor={countFor} onPrevious={() => changePage(-1)} onNext={() => changePage(1)}
              canGoBack={offset > 0} canGoForward={offset + DAYS_PER_PAGE <= MAX_DAYS_AHEAD} />

            {slotMessage && <p className="notice notice--warning" role="alert">{slotMessage}</p>}
            {anyDayFailed && <div className="notice notice--error" role="alert">
              <p>No pudimos consultar algunos días.</p>
              <Button variant="secondary" onClick={retry}>Reintentar</Button>
            </div>}
            {(!activeDay || activeDay.status === 'loading') && <p role="status">Buscando horarios…</p>}
            {activeDay?.status === 'ready' && (slots.length ? (
              <SlotPicker slots={slots} selectedKey={selected && slotKey(selected)} disabled={busy}
                onSelect={(slot) => { setSelected(slot); setSlotMessage(''); }} />
            ) : (
              <p className="empty-hint">No quedan horarios este día. {firstAvailable
                ? 'Probá con un día marcado con un punto.' : 'Mirá los días siguientes.'}</p>
            ))}
            <p className="fine-print">Horarios de Uruguay. No se puede pasar el turno para hoy.</p>
          </section>

          <StickyActionBar label="Nuevo horario"
            title={selected ? shortAppointment(selected.startsAt) : 'Elegí un horario'}
            detail={selected ? 'con ' + booking.professionalName : 'Antes: ' + shortAppointment(booking.startsAt)}>
            <button type="button" className="button button--primary" disabled={!selected || busy}
              onClick={() => { setError(''); setConfirming(true); }}>Continuar</button>
          </StickyActionBar>
        </>}
      </div>
    </div>

    {confirming && selected && <RescheduleBookingDialog booking={booking} startsAt={selected.startsAt}
      busy={busy} error={error} onConfirm={confirm} onClose={() => setConfirming(false)} />}
  </section>;
}
