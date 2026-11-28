import { useRef, useState } from 'react';
import { apiAssetUrl } from '../../../api/httpClient.js';
import Icon from '../../../components/ui/Icon.jsx';

/**
 * Fotos del tratamiento en una tira que se desliza con el dedo (scroll-snap, sin librerías).
 * Con mouse no hay gesto de deslizar: las flechas y el contador aparecen en pantallas con hover.
 * Con una sola foto se muestra entera, sin tira.
 */
export default function ServiceGallery({ service }) {
  const images = service.images ?? [];
  const strip = useRef(null);
  const [current, setCurrent] = useState(0);
  if (images.length === 0) return null;
  const many = images.length > 1;

  function track() {
    const element = strip.current;
    const item = element?.firstElementChild;
    if (!item) return;
    setCurrent(Math.round(element.scrollLeft / (item.getBoundingClientRect().width || 1)));
  }

  function go(index) {
    const target = strip.current?.children[index];
    target?.scrollIntoView?.({ behavior: 'smooth', block: 'nearest', inline: 'start' });
    setCurrent(index);
  }

  return <div className="service-gallery-wrap">
    <ul ref={strip} onScroll={track} className={`service-gallery${many ? '' : ' service-gallery--single'}`}
      aria-label={`Fotos de ${service.name}`} tabIndex={many ? 0 : undefined}>
      {images.map((image, index) => <li key={image.id}>
        <img src={apiAssetUrl(image.url)} loading={index === 0 ? 'eager' : 'lazy'} decoding="async"
          alt={many ? `Foto ${index + 1} de ${images.length} de ${service.name}` : `Foto de ${service.name}`} />
      </li>)}
    </ul>
    {many && <div className="service-gallery__controls">
      <button type="button" className="service-gallery__arrow" aria-label="Foto anterior"
        disabled={current === 0} onClick={() => go(current - 1)}><Icon name="chevronLeft" /></button>
      <span aria-hidden="true">{current + 1} / {images.length}</span>
      <button type="button" className="service-gallery__arrow" aria-label="Foto siguiente"
        disabled={current >= images.length - 1} onClick={() => go(current + 1)}><Icon name="chevronRight" /></button>
    </div>}
  </div>;
}
