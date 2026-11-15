import { servicePalette } from '../../catalog/serviceDisplay.js';

/** Miniatura del servicio: inicial sobre color hasta que los servicios tengan foto. */
export default function ServiceThumb({ service }) {
  return <span className={`service-thumb service-thumb--${servicePalette(service.id)}`} aria-hidden="true">
    {service.name.trim().charAt(0).toUpperCase()}
  </span>;
}
