import { Link } from 'react-router-dom';
import usePublicServices from '../../hooks/usePublicServices.js';
import ServiceRow from './ServiceRow.jsx';

/** Algunos tratamientos para empezar a reservar desde el inicio. */
export default function ServicePreview({ title = 'Tratamientos', limit = 3 }) {
  const { services } = usePublicServices();
  if (!services?.length) return null;
  return (
    <section className="service-preview" aria-labelledby="service-preview-title">
      <div className="section-heading">
        <h2 id="service-preview-title">{title}</h2>
        <Link to="/tratamientos">Ver todos</Link>
      </div>
      <div className="client-service-list">
        {services.slice(0, limit).map((service) => <ServiceRow key={service.id} service={service} headingLevel={3} />)}
      </div>
    </section>
  );
}
