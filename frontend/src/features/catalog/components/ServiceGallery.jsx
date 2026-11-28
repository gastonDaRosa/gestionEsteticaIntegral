import { apiAssetUrl } from '../../../api/httpClient.js';

/**
 * Fotos del tratamiento en una tira que se desliza con el dedo (scroll-snap, sin librerías).
 * Con una sola foto se muestra entera, sin tira.
 */
export default function ServiceGallery({ service }) {
  const images = service.images ?? [];
  if (images.length === 0) return null;
  return <ul className={`service-gallery${images.length === 1 ? ' service-gallery--single' : ''}`}
    aria-label={`Fotos de ${service.name}`} tabIndex={images.length > 1 ? 0 : undefined}>
    {images.map((image, index) => <li key={image.id}>
      <img src={apiAssetUrl(image.url)} loading={index === 0 ? 'eager' : 'lazy'} decoding="async"
        alt={images.length === 1 ? `Foto de ${service.name}` : `Foto ${index + 1} de ${images.length} de ${service.name}`} />
    </li>)}
  </ul>;
}
