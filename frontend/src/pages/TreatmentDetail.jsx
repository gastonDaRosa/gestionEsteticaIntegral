import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { getPublicService, getServiceAvailability, getServiceProfessionals } from '../api/catalogApi.js';
import { getBookingPreview } from '../api/bookingsApi.js';
import Button from '../components/ui/Button.jsx';
import PageHeading from '../components/ui/PageHeading.jsx';
import { serviceMoney } from './TreatmentCatalog.jsx';
import '../styles/catalog.css';

function businessDate(offset = 0) {
  const parts = new Intl.DateTimeFormat('en-CA', {
    timeZone: 'America/Montevideo', year: 'numeric', month: '2-digit', day: '2-digit',
  }).formatToParts(new Date());
  const part = (type) => parts.find((item) => item.type === type).value;
  const date = new Date(Date.UTC(Number(part('year')), Number(part('month')) - 1, Number(part('day'))));
  date.setUTCDate(date.getUTCDate() + offset);
  return date.toISOString().slice(0, 10);
}

export default function TreatmentDetail({ id }) {
  const navigate = useNavigate();
  const [service, setService] = useState(null);
  const [professionals, setProfessionals] = useState([]);
  const [selectedProfessional, setSelectedProfessional] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const [attempt, setAttempt] = useState(0);
  const [date, setDate] = useState(() => businessDate(1));
  const [queryDate, setQueryDate] = useState('');
  const [slots, setSlots] = useState([]);
  const [slotsLoading, setSlotsLoading] = useState(false);
  const [slotsError, setSlotsError] = useState('');
  const [slotAttempt, setSlotAttempt] = useState(0);
  const [selecting, setSelecting] = useState(false);
  const selection = useRef(null);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setService(null);
    setError('');
    setQueryDate('');
    Promise.all([getPublicService(id, controller.signal), getServiceProfessionals(id, controller.signal)])
      .then(([data, availableProfessionals]) => {
      if (!controller.signal.aborted) {
        setService(data);
        setProfessionals(availableProfessionals);
        setSelectedProfessional((current) => availableProfessionals.some((option) =>
          option.professionalServiceId === current) ? current
          : availableProfessionals.length === 1 ? availableProfessionals[0].professionalServiceId : '');
      }
    }).catch((failure) => {
      if (!controller.signal.aborted) setError(failure.status === 404
        ? 'El servicio ya no se encuentra disponible.' : 'No pudimos consultar el servicio.');
    }).finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => { controller.abort(); selection.current?.abort(); };
  }, [id, attempt]);

  useEffect(() => {
    if (!queryDate || !service) return undefined;
    const controller = new AbortController();
    setSlotsLoading(true);
    setSlots([]);
    setSlotsError('');
    getServiceAvailability(id, queryDate, controller.signal).then((data) => {
      if (!controller.signal.aborted) setSlots(data);
    }).catch((failure) => {
      if (controller.signal.aborted) return;
      if (failure.status === 404) {
        setService(null);
        setError('El servicio ya no se encuentra disponible.');
      } else setSlotsError('No pudimos consultar la disponibilidad. Podés reintentar.');
    }).finally(() => { if (!controller.signal.aborted) setSlotsLoading(false); });
    return () => controller.abort();
  }, [id, queryDate, slotAttempt, service]);

  async function choose(slot) {
    if (selection.current || selecting) return;
    const controller = new AbortController();
    selection.current = controller;
    setSelecting(true);
    setSlotsError('');
    try {
      await getBookingPreview(slot.professionalServiceId, slot.startsAt, controller.signal);
      if (!controller.signal.aborted) navigate('/reservar?' + new URLSearchParams({
        professionalServiceId: slot.professionalServiceId, startsAt: slot.startsAt,
      }));
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure.status === 404) {
        setService(null);
        setSlots([]);
        setError('El servicio o el profesional ya no se encuentra disponible.');
      } else if (failure.status === 409) {
        // Refresh first, then preserve the conflict message alongside the new options.
        let fresh;
        try {
          fresh = await getServiceAvailability(id, queryDate, controller.signal);
        } catch (refreshFailure) {
          if (controller.signal.aborted) return;
          setSlots([]);
          if (refreshFailure.status === 404) {
            setService(null);
            setError('El servicio ya no se encuentra disponible.');
          } else setSlotsError('No pudimos actualizar los horarios. Reintentá la consulta.');
          return;
        }
        if (!controller.signal.aborted) {
          setSlots(fresh);
          setSlotsError('El horario seleccionado ya no está disponible. Elegí otro horario.');
        }
      } else setSlotsError('No pudimos verificar el horario. Podés reintentar.');
    } finally {
      selection.current = null;
      if (!controller.signal.aborted) setSelecting(false);
    }
  }

  const visibleSlots = selectedProfessional
    ? slots.filter((slot) => slot.professionalServiceId === selectedProfessional) : [];

  return <>
    {loading && <p role="status">Cargando tratamiento…</p>}
    {error && <div role="alert"><p>{error}</p>
      {!error.includes('ya no') && <Button onClick={() => setAttempt((value) => value + 1)}>Reintentar</Button>}
    </div>}
    {service && !loading && <>
      <PageHeading title={service.name} description={service.description || 'Conocé el servicio antes de reservar.'} />
      <div className="catalog-card">
        <dl className="catalog-facts">
          <div><dt>Duración</dt><dd>{service.durationMinutes} minutos</dd></div>
          <div><dt>Precio vigente</dt><dd>{serviceMoney(service.currentPrice)}</dd></div>
          <div><dt>Seña prevista</dt><dd>{serviceMoney(service.currentDeposit)}</dd></div>
        </dl>
        <h2>Condiciones vigentes</h2>
        <p className="catalog-description">{service.conditions || 'No se informaron condiciones adicionales.'}</p>
      </div>
      <h2>Consultar disponibilidad</h2>
      <p>Horarios de Uruguay. Consultar o elegir un horario no lo retiene ni genera una reserva.</p>
      {professionals.length > 0 ? <label className="catalog-professional" htmlFor="availability-professional">
        Profesional
        <select id="availability-professional" value={selectedProfessional}
          onChange={(event) => setSelectedProfessional(event.target.value)}>
          {professionals.length > 1 && <option value="">Elegí un profesional</option>}
          {professionals.map((professional) => <option key={professional.professionalServiceId}
            value={professional.professionalServiceId}>{professional.name}</option>)}
        </select>
      </label> : <p>Este tratamiento todavía no tiene profesionales disponibles para reservar.</p>}
      <form className="catalog-date" onSubmit={(event) => {
        event.preventDefault(); setQueryDate(date); setSlotAttempt((value) => value + 1);
      }}>
        <label htmlFor="availability-date">Día de la consulta</label>
        <input id="availability-date" type="date" required value={date}
          min={businessDate()} max={businessDate(365)} disabled={selecting}
          onChange={(event) => setDate(event.target.value)} />
        <Button type="submit" disabled={selecting || slotsLoading}>Consultar horarios</Button>
      </form>
      {slotsLoading && <p role="status">Consultando disponibilidad…</p>}
      {slotsError && <div role="alert"><p>{slotsError}</p>
        <Button disabled={selecting} onClick={() => setSlotAttempt((value) => value + 1)}>Reintentar consulta</Button>
      </div>}
      {queryDate && !slotsLoading && <div aria-live="polite">
        <h3>Horarios para {queryDate.split('-').reverse().join('/')}</h3>
        {!selectedProfessional && professionals.length > 0 && <p>Elegí un profesional para ver sus horarios.</p>}
        {selectedProfessional && !visibleSlots.length && !slotsError &&
          <p>No hay horarios disponibles para este día. Consultá otra fecha o tratamiento.</p>}
        <div className="catalog-slots">{visibleSlots.map((slot) => <Button key={slot.professionalServiceId + slot.startsAt}
          variant="secondary" disabled={selecting} onClick={() => choose(slot).catch((failure) => {
            if (failure.name !== 'AbortError') setSlotsError('No pudimos actualizar los horarios. Reintentá la consulta.');
          })}>
          {slot.startsAt.slice(11, 16)} · {slot.professionalName}
        </Button>)}</div>
      </div>}
      {selecting && <p role="status">Verificando el horario…</p>}
    </>}
  </>;
}
