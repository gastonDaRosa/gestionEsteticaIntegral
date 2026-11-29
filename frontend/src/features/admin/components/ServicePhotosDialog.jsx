import { useRef, useState } from 'react';
import Dialog from './Dialog.jsx';
import Button from '../../../components/ui/Button.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import { apiAssetUrl } from '../../../api/httpClient.js';
import { deleteServiceImage, reorderServiceImages, uploadServiceImage } from '../../../api/servicesApi.js';
import { resizeImage } from '../../../utils/resizeImage.js';

const MAX_PHOTOS = 5;
const MAX_BYTES = 5 * 1024 * 1024;
const ACCEPT = 'image/jpeg,image/png,image/webp';

/**
 * Fotos de un servicio. A diferencia del formulario, cada cambio se guarda al instante,
 * por eso no hay botón Guardar: lo que se ve es lo que ve la clienta.
 */
export default function ServicePhotosDialog({ service, onChanged, onClose }) {
  const [photos, setPhotos] = useState(service.images ?? []);
  const [busy, setBusy] = useState('');
  const [error, setError] = useState('');
  const [status, setStatus] = useState('');
  const input = useRef(null);
  const free = MAX_PHOTOS - photos.length;

  function changed(next, message) {
    setPhotos(next);
    onChanged(service.id, next);
    setStatus(message);
  }

  async function add(event) {
    const chosen = Array.from(event.target.files ?? []);
    event.target.value = '';
    if (chosen.length === 0) return;
    setError('');
    setStatus('');
    const files = chosen.slice(0, free);
    let next = photos;
    try {
      for (let index = 0; index < files.length; index++) {
        setBusy(files.length > 1 ? `Subiendo ${index + 1} de ${files.length}…` : 'Subiendo foto…');
        const file = await resizeImage(files[index]);
        if (file.size > MAX_BYTES) throw new Error(`"${files[index].name}" pesa más de 5 MB.`);
        next = [...next, await uploadServiceImage(service.id, file)];
        changed(next, '');
      }
      const skipped = chosen.length - files.length;
      setStatus(skipped > 0
        ? `Se agregaron ${files.length}. Quedaron afuera ${skipped} porque el máximo es ${MAX_PHOTOS}.`
        : files.length === 1 ? 'Foto agregada.' : `Se agregaron ${files.length} fotos.`);
    } catch (problem) {
      setError(problem.message || 'No se pudo subir la foto.');
    } finally {
      setBusy('');
    }
  }

  async function move(index, offset) {
    const target = index + offset;
    const order = photos.map((photo) => photo.id);
    [order[index], order[target]] = [order[target], order[index]];
    await run('Guardando orden…', async () => {
      const next = await reorderServiceImages(service.id, order);
      changed(next, target === 0 ? 'Es la nueva portada.' : 'Orden guardado.');
    });
  }

  async function remove(photo) {
    await run('Quitando foto…', async () => {
      await deleteServiceImage(service.id, photo.id);
      changed(photos.filter((item) => item.id !== photo.id).map((item, position) => ({ ...item, position })),
        'Foto quitada.');
    });
  }

  async function run(label, action) {
    setBusy(label);
    setError('');
    setStatus('');
    try {
      await action();
    } catch (problem) {
      setError(problem.message || 'No se pudo guardar el cambio.');
    } finally {
      setBusy('');
    }
  }

  return <Dialog title="Fotos" description={service.name} onClose={onClose} busy={Boolean(busy)}
    footer={<Button variant="secondary" data-dialog-dismiss disabled={Boolean(busy)}>Listo</Button>}>
    <p className="admin-muted">Hasta {MAX_PHOTOS} fotos. La primera es la portada del catálogo. Los cambios se guardan solos.</p>
    {error && <p role="alert" className="admin-alert">{error}</p>}
    <p role="status" className="service-photos__status">{busy || status}</p>
    <ol className="service-photos" aria-label={`Fotos de ${service.name}`}>
      {photos.map((photo, index) => <li key={photo.id} className="service-photo">
        <img src={apiAssetUrl(photo.url)} alt={`Foto ${index + 1} de ${service.name}`} loading="lazy" />
        {index === 0 && <span className="service-photo__cover">Portada</span>}
        <div className="service-photo__actions">
          <button type="button" className="icon-button" disabled={Boolean(busy) || index === 0}
            aria-label={`Mover la foto ${index + 1} antes`} onClick={() => move(index, -1)}>
            <Icon name="chevronLeft" size={18} />
          </button>
          <button type="button" className="icon-button" disabled={Boolean(busy) || index === photos.length - 1}
            aria-label={`Mover la foto ${index + 1} después`} onClick={() => move(index, 1)}>
            <Icon name="chevronRight" size={18} />
          </button>
          <button type="button" className="icon-button service-photo__remove" disabled={Boolean(busy)}
            aria-label={`Quitar la foto ${index + 1}`} onClick={() => remove(photo)}>
            <Icon name="trash" size={18} />
          </button>
        </div>
      </li>)}
      {free > 0 && <li className="service-photo service-photo--add">
        <button type="button" disabled={Boolean(busy)} onClick={() => input.current?.click()}>
          <Icon name="plus" size={22} />
          <span>{photos.length === 0 ? 'Agregar fotos' : 'Agregar'}</span>
        </button>
      </li>}
    </ol>
    <input ref={input} type="file" accept={ACCEPT} multiple hidden onChange={add}
      aria-label="Elegir fotos del servicio" data-testid="service-photo-input" />
  </Dialog>;
}
