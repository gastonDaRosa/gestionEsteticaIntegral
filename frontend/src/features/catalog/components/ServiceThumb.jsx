import { apiAssetUrl } from '../../../api/httpClient.js';
import { servicePalette } from '../serviceDisplay.js';

/** Miniatura del servicio: la portada si tiene fotos; si no, la inicial sobre color. */
export default function ServiceThumb({ service }) {
  const cover = service.images?.[0];
  if (cover) {
    return <img className="service-thumb service-thumb--photo" src={apiAssetUrl(cover.url)} alt=""
      loading="lazy" decoding="async" />;
  }
  return <span className={`service-thumb service-thumb--${servicePalette(service.id)}`} aria-hidden="true">
    {service.name.trim().charAt(0).toUpperCase()}
  </span>;
}
