import { useState } from 'react';
import { filterServices } from '../serviceDisplay.js';
import usePublicServices from '../hooks/usePublicServices.js';
import Button from '../../../components/ui/Button.jsx';
import EmptyState from '../../../components/ui/EmptyState.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import ServiceRow from '../components/ServiceRow.jsx';

// Cuando los servicios tengan categoría, los chips de filtro van entre la búsqueda y la lista.
export default function TreatmentCatalog() {
  const { services, error, retry } = usePublicServices();
  const [query, setQuery] = useState('');

  if (error) return <div className="notice notice--error" role="alert"><p>No pudimos consultar los tratamientos.</p>
    <Button onClick={retry}>Reintentar</Button></div>;
  if (!services) return <p role="status">Cargando tratamientos…</p>;
  if (!services.length) return <EmptyState title="No hay tratamientos publicados">
    <p>Volvé a consultar más adelante.</p></EmptyState>;

  const visible = filterServices(services, query);
  return <>
    <label className="search-field">
      <Icon name="search" size={18} />
      <span className="visually-hidden">Buscar tratamiento</span>
      <input type="search" value={query} placeholder="Buscar tratamiento"
        onChange={(event) => setQuery(event.target.value)} />
    </label>
    {visible.length ? <div className="client-service-list">
      {visible.map((service) => <ServiceRow key={service.id} service={service} />)}
    </div> : <p className="empty-hint" role="status">No encontramos tratamientos con “{query.trim()}”.</p>}
  </>;
}
