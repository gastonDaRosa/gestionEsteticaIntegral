import { useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { getPublicService, getServiceProfessionals } from '../../../api/catalogApi.js';
import { getBookingPreview } from '../../../api/bookingsApi.js';
import { ANY_PROFESSIONAL, slotKey, visibleSlots } from '../../booking/availability.js';
import useDaysAvailability from '../../booking/hooks/useDaysAvailability.js';
import { addDays, businessDate, shortAppointment } from '../../../utils/dates.js';
import Button from '../../../components/ui/Button.jsx';
import ChoiceChips from '../../../components/ui/ChoiceChips.jsx';
import DayStrip from '../components/DayStrip.jsx';
import SlotPicker from '../components/SlotPicker.jsx';
import StickyActionBar from '../../../components/ui/StickyActionBar.jsx';
import ServiceThumb from '../components/ServiceThumb.jsx';
import ServiceGallery from '../components/ServiceGallery.jsx';
import { serviceFacts } from '../serviceDisplay.js';
import RichText from '../../../components/ui/RichText.jsx';

// Cantidad de días visibles en la tira y hasta dónde se puede reservar.
export const DAYS_PER_PAGE = 7;
const MAX_DAYS_AHEAD = 365;
const GONE = 'El servicio ya no se encuentra disponible.';

function pageDates(offset) {
  return Array.from({ length: DAYS_PER_PAGE }, (_, index) => addDays(businessDate(), offset + index));
}

/** Paso 1 de la reserva: elegir día y hora del tratamiento. */
export default function TreatmentDetail({ id }) {
  const navigate = useNavigate();
  const [service, setService] = useState(null);
  const [professionals, setProfessionals] = useState([]);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [attempt, setAttempt] = useState(0);
  const [professional, setProfessional] = useState(ANY_PROFESSIONAL);
  const [offset, setOffset] = useState(0);
  const [chosenDate, setChosenDate] = useState(null);
  const [selected, setSelected] = useState(null);
  const [verifying, setVerifying] = useState(false);
  const [slotMessage, setSlotMessage] = useState('');
  const verification = useRef(null);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setService(null);
    setError('');
    Promise.all([getPublicService(id, controller.signal), getServiceProfessionals(id, controller.signal)])
      .then(([data, options]) => {
        if (controller.signal.aborted) return;
        setService(data);
        setProfessionals(options);
      })
      .catch((failure) => {
        if (!controller.signal.aborted) {
          setError(failure.status === 404 ? GONE : 'No pudimos consultar el servicio.');
        }
      })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => { controller.abort(); verification.current?.abort(); };
  }, [id, attempt]);

  const dates = useMemo(() => pageDates(offset), [offset]);
  const { days, retry, refresh } = useDaysAvailability(id, dates,
    { enabled: Boolean(service) && professionals.length > 0 });

  const countFor = (date) => visibleSlots(days[date]?.slots || [], professional).length;
  const firstAvailable = dates.find((date) => days[date]?.status === 'ready' && countFor(date) > 0);
  const activeDate = chosenDate && dates.includes(chosenDate) ? chosenDate : firstAvailable || dates[0];
  const activeDay = days[activeDate];
  const slots = visibleSlots(activeDay?.slots || [], professional);
  const anyDayFailed = dates.some((date) => days[date]?.status === 'error');
  const serviceRemoved = dates.some((date) => days[date]?.error?.status === 404);

  useEffect(() => {
    if (serviceRemoved) { setService(null); setError(GONE); }
  }, [serviceRemoved]);

  function chooseDate(date) {
    setChosenDate(date);
    setSelected(null);
    setSlotMessage('');
  }

  function changePage(step) {
    setOffset((value) => Math.min(Math.max(value + step * DAYS_PER_PAGE, 0), MAX_DAYS_AHEAD));
    setChosenDate(null);
    setSelected(null);
  }

  function chooseProfessional(value) {
    setProfessional(value);
    setSelected(null);
  }

  async function continueToBooking() {
    if (!selected || verifying) return;
    const controller = new AbortController();
    verification.current = controller;
    setVerifying(true);
    setSlotMessage('');
    try {
      await getBookingPreview(selected.professionalServiceId, selected.startsAt, controller.signal);
      if (!controller.signal.aborted) navigate('/reservar?' + new URLSearchParams({
        professionalServiceId: selected.professionalServiceId, startsAt: selected.startsAt,
      }));
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure.status === 404) {
        setService(null);
        setError('El servicio o el profesional ya no se encuentra disponible.');
      } else if (failure.status === 409) {
        setSelected(null);
        setSlotMessage('Ese horario se acaba de ocupar. Elegí otro.');
        await refresh(activeDate, controller.signal).catch(() => {
          if (!controller.signal.aborted) setSlotMessage('Ese horario se acaba de ocupar. Actualizá los horarios para ver los libres.');
        });
      } else {
        setSlotMessage('No pudimos verificar el horario. Probá de nuevo.');
      }
    } finally {
      verification.current = null;
      if (!controller.signal.aborted) setVerifying(false);
    }
  }

  if (loading) return <p role="status">Cargando tratamiento…</p>;
  if (error) {
    return <div className="notice notice--error" role="alert">
      <p>{error}</p>
      {!error.includes('ya no') && <Button onClick={() => setAttempt((value) => value + 1)}>Reintentar</Button>}
    </div>;
  }
  if (!service) return null;

  const chips = [{ value: ANY_PROFESSIONAL, label: 'Cualquiera' },
    ...professionals.map((option) => ({ value: option.professionalServiceId, label: option.name }))];

  // En la PC: información del tratamiento a la izquierda, día y hora a la derecha.
  return <div className="split-layout">
    <div className="split-layout__aside">
      <ServiceGallery service={service} />
      <header className="treatment-header">
        {!service.images?.length && <ServiceThumb service={service} />}
        <div>
          <h1>{service.name}</h1>
          <p className="treatment-header__facts">{serviceFacts(service)}</p>
        </div>
      </header>
      {service.description && <RichText className="treatment-description" text={service.description} />}
      {service.conditions && <details className="treatment-conditions">
        <summary>Condiciones del servicio</summary>
        <p>{service.conditions}</p>
      </details>}
    </div>

    <div className="split-layout__main">
      {professionals.length === 0 ? (
        <div className="notice">
          <p>Este tratamiento todavía no tiene profesionales disponibles para reservar.</p>
        </div>
      ) : (
        <section className="booking-step" aria-labelledby="schedule-title">
          <h2 id="schedule-title" className="visually-hidden">Elegí día y hora</h2>
          {professionals.length > 1 && <>
            <span className="section-label" id="professional-label">Con quién</span>
            <ChoiceChips label="Profesional" options={chips} value={professional}
              onChange={chooseProfessional} disabled={verifying} />
          </>}
          <DayStrip dates={dates} days={days} selected={activeDate} onSelect={chooseDate}
            countFor={countFor} onPrevious={() => changePage(-1)} onNext={() => changePage(1)}
            canGoBack={offset > 0} canGoForward={offset + DAYS_PER_PAGE <= MAX_DAYS_AHEAD} />

          {slotMessage && <p className="notice notice--warning" role="alert">{slotMessage}</p>}
          {anyDayFailed && !serviceRemoved && <div className="notice notice--error" role="alert">
            <p>No pudimos consultar algunos días.</p>
            <Button variant="secondary" onClick={retry}>Reintentar</Button>
          </div>}
          {(!activeDay || activeDay.status === 'loading') && <p role="status">Buscando horarios…</p>}
          {activeDay?.status === 'ready' && (slots.length ? (
            <SlotPicker slots={slots} selectedKey={selected && slotKey(selected)} disabled={verifying}
              onSelect={setSelected} />
          ) : (
            <p className="empty-hint">No quedan horarios este día. {firstAvailable
              ? 'Probá con un día marcado con un punto.' : 'Mirá los días siguientes.'}</p>
          ))}
          <p className="fine-print">Horarios de Uruguay. El horario se reserva recién cuando confirmás en el paso siguiente.</p>
        </section>
      )}

      {professionals.length > 0 && <StickyActionBar label="Horario elegido"
        title={selected ? shortAppointment(selected.startsAt) : 'Elegí un horario'}
        detail={selected ? 'con ' + selected.professionalName : serviceFacts(service)}>
        <button type="button" className="button button--primary" disabled={!selected || verifying}
          onClick={continueToBooking}>{verifying ? 'Verificando…' : 'Continuar'}</button>
      </StickyActionBar>}
    </div>
  </div>;
}
