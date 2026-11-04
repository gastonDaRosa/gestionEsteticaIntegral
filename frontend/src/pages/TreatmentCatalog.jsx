import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { getPublicServices } from '../api/catalogApi.js';
import Button from '../components/ui/Button.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import '../styles/catalog.css';

export const serviceMoney = (value) => new Intl.NumberFormat('es-UY', {
  style: 'currency', currency: 'UYU',
}).format(Number(value));

export default function TreatmentCatalog() {
  const [services, setServices] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(false);
  const [attempt, setAttempt] = useState(0);
  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError(false);
    getPublicServices(controller.signal).then((data) => {
      if (!controller.signal.aborted) setServices(data);
    }).catch(() => {
      if (!controller.signal.aborted) setError(true);
    }).finally(() => {
      if (!controller.signal.aborted) setLoading(false);
    });
    return () => controller.abort();
  }, [attempt]);
  if (loading) return <p role="status">Cargando tratamientos…</p>;
  if (error) return <div role="alert"><p>No pudimos consultar los tratamientos.</p>
    <Button onClick={() => setAttempt((value) => value + 1)}>Reintentar</Button></div>;
  if (!services.length) return <EmptyState title="No hay tratamientos publicados">
    <p>Volvé a consultar más adelante.</p></EmptyState>;
  return <div className="catalog-grid">{services.map((service) => (
    <article className="catalog-card" key={service.id}>
      <h2>{service.name}</h2>
      {service.description && <p className="catalog-description">{service.description}</p>}
      <p>{service.durationMinutes} minutos · {serviceMoney(service.currentPrice)}</p>
      <Link className="button button--primary" to={'/tratamientos/' + service.id}>
        Ver detalle y disponibilidad<span className="service-sr-only"> de {service.name}</span>
      </Link>
    </article>
  ))}</div>;
}
