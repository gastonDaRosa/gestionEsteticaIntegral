import { useEffect, useState } from 'react';
import PageHeading from '../components/ui/PageHeading.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import Button from '../components/ui/Button.jsx';
import { listPublicServices } from '../api/publicCatalogApi.js';
import '../styles/catalog.css';

const money = new Intl.NumberFormat('es-UY', { style: 'currency', currency: 'UYU' });

export default function CatalogPage({ kind }) {
  const isPack = kind === 'pack';
  const [services, setServices] = useState([]);
  const [loading, setLoading] = useState(!isPack);
  const [error, setError] = useState('');
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    if (isPack) return undefined;
    const controller = new AbortController();
    listPublicServices(controller.signal)
      .then(setServices)
      .catch(() => { if (!controller.signal.aborted) setError('No pudimos consultar los tratamientos.'); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [isPack, attempt]);

  return (
    <section className="container page-section">
      <PageHeading
        title={isPack ? 'Packs y cuponeras' : 'Tratamientos'}
        description={isPack ? 'Más momentos de bienestar.' : 'Encontrá un momento para vos.'}
      />
      {isPack && <EmptyState title="Packs próximamente">
        <p>El catálogo de packs estará disponible próximamente.</p>
      </EmptyState>}
      {!isPack && loading && <p role="status">Cargando tratamientos…</p>}
      {!isPack && error && <div role="alert" className="catalog-feedback">
        <p>{error}</p>
        <Button variant="secondary" onClick={() => { setError(''); setLoading(true); setAttempt((n) => n + 1); }}>
          Volver a intentar
        </Button>
      </div>}
      {!isPack && !loading && !error && services.length === 0 &&
        <EmptyState title="No hay tratamientos publicados">
          <p>Consultá nuevamente cuando se publiquen tratamientos.</p>
        </EmptyState>}
      {!isPack && !loading && !error && services.length > 0 &&
        <div className="catalog-grid">
          {services.map((service) => <article className="catalog-card" key={service.id}>
            <h2>{service.name}</h2>
            <p>{service.durationMinutes} minutos · {money.format(service.currentPrice)}</p>
            <Button to={`/tratamientos/${service.id}`}>Ver horarios</Button>
          </article>)}
        </div>}
    </section>
  );
}
