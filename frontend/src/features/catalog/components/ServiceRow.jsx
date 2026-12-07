import { Link } from 'react-router-dom';
import { serviceFacts } from '../serviceDisplay.js';
import { plainText } from '../../../utils/richText.js';
import ServiceThumb from './ServiceThumb.jsx';

/** Fila del catálogo: toda la fila lleva al tratamiento. */
export default function ServiceRow({ service, to = '/tratamientos/' + service.id, action, headingLevel = 2 }) {
  const Heading = `h${headingLevel}`;
  return (
    <article className="service-row">
      <ServiceThumb service={service} />
      <div className="service-row__text">
        <Heading><Link className="stretched-link" to={to}>{service.name}</Link></Heading>
        <p>{serviceFacts(service)}</p>
        {service.description && <p className="service-row__description">{plainText(service.description)}</p>}
      </div>
      {action || <span className="service-row__chevron" aria-hidden="true">›</span>}
    </article>
  );
}
