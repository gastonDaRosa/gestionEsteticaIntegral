import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import PageHeading from '../components/ui/PageHeading.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import { getPublicAvailability, getPublicProfessionals, getPublicService } from '../api/publicCatalogApi.js';
import { currentLocalDate } from '../localDateTime.js';
import '../styles/catalog.css';

function tomorrow() {
  const date = new Date();
  date.setDate(date.getDate() + 1);
  const two = (value) => String(value).padStart(2, '0');
  return `${date.getFullYear()}-${two(date.getMonth() + 1)}-${two(date.getDate())}`;
}

export default function CatalogDetailPage({ kind }) {
  const isPack = kind === 'pack';
  const { id } = useParams();
  const [service, setService] = useState(null);
  const [professionals, setProfessionals] = useState([]);
  const [selectedProfessional, setSelectedProfessional] = useState('');
  const [date, setDate] = useState(tomorrow);
  const [slots, setSlots] = useState([]);
  const [loading, setLoading] = useState(!isPack);
  const [error, setError] = useState('');
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    if (isPack) return undefined;
    const controller = new AbortController();
    setLoading(true);
    setError('');
    Promise.all([
      getPublicService(id, controller.signal),
      getPublicProfessionals(id, controller.signal),
      getPublicAvailability(id, date, controller.signal),
    ]).then(([selectedService, availableProfessionals, availableSlots]) => {
      setService(selectedService);
      setProfessionals(availableProfessionals);
      setSelectedProfessional((current) =>
        availableProfessionals.some((professional) => professional.professionalServiceId === current)
          ? current : '');
      setSlots(availableSlots);
    }).catch((requestError) => {
      if (!controller.signal.aborted) setError(requestError.status === 404
        ? 'Este tratamiento ya no está disponible.' : 'No pudimos consultar los horarios.');
    }).finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [id, date, isPack, attempt]);

  const time = (value) => value.slice(11, 16);
  const visibleSlots = slots.filter((slot) => slot.professionalServiceId === selectedProfessional);
  const reservationLink = (slot) => `/reservar?${new URLSearchParams({
    professionalServiceId: slot.professionalServiceId,
    startsAt: slot.startsAt,
  })}`;

  return (
    <section className="container page-section">
      <Link className="back-link" to={isPack ? '/packs' : '/tratamientos'}>
        <span aria-hidden="true">← </span>
        {isPack ? 'Volver a packs' : 'Volver a tratamientos'}
      </Link>
      <PageHeading
        title={isPack ? 'Detalle de pack' : 'Detalle de tratamiento'}
        description={
          isPack ? 'Todo lo que incluye tu experiencia.' : 'Conocé el servicio antes de reservar.'
        }
      />
      {isPack && <EmptyState title="Información no disponible">
        <p>El detalle del pack estará disponible próximamente.</p>
      </EmptyState>}
      {!isPack && <div className="catalog-detail">
        {service && <div className="catalog-card">
          <h2>{service.name}</h2>
          <p>Duración: {service.durationMinutes} minutos</p>
          <p>Precio: {new Intl.NumberFormat('es-UY', { style: 'currency', currency: 'UYU' }).format(service.currentPrice)}</p>
        </div>}
        {professionals.length > 0 && <label className="catalog-date" htmlFor="booking-professional">
          Profesional
          <select id="booking-professional" value={selectedProfessional}
            onChange={(event) => setSelectedProfessional(event.target.value)}>
            <option value="">Elegí un profesional</option>
            {professionals.map((professional) => <option
              key={professional.professionalServiceId} value={professional.professionalServiceId}>
              {professional.name}
            </option>)}
          </select>
        </label>}
        <label className="catalog-date" htmlFor="booking-date">Fecha del turno
          <input id="booking-date" type="date" min={currentLocalDate()} value={date}
            onChange={(event) => setDate(event.target.value)} />
        </label>
        {loading && <p role="status">Buscando horarios disponibles…</p>}
        {error && <div role="alert" className="catalog-feedback">
          <p>{error}</p>
          <button className="button button--secondary" type="button" onClick={() => setAttempt((n) => n + 1)}>
            Volver a intentar
          </button>
        </div>}
        {!loading && !error && professionals.length === 0 &&
          <p>Este tratamiento todavía no tiene profesionales disponibles para reservar.</p>}
        {!loading && !error && professionals.length > 0 && !selectedProfessional &&
          <p>Elegí un profesional para ver sus horarios.</p>}
        {!loading && !error && selectedProfessional && visibleSlots.length === 0 &&
          <p>No hay turnos disponibles para esta fecha. Probá con otro día.</p>}
        {!loading && !error && selectedProfessional && visibleSlots.length > 0 && <div className="catalog-slots">
          <h2>Horarios disponibles</h2>
          <ul>
            {visibleSlots.map((slot) => <li key={`${slot.professionalServiceId}-${slot.startsAt}`}>
              <span>{time(slot.startsAt)}</span>
              <Link className="button button--secondary" to={reservationLink(slot)}>Elegir horario</Link>
            </li>)}
          </ul>
        </div>}
      </div>}
    </section>
  );
}
