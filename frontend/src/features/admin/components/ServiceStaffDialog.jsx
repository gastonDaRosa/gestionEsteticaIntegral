import { useState } from 'react';
import { publishService } from '../../../api/servicesApi.js';
import { assignProfessionalService } from '../../../api/professionalsApi.js';
import Button from '../../../components/ui/Button.jsx';
import Dialog from './Dialog.jsx';
import {
  availabilityModeName, defaultAvailabilityMode, professionalsFor,
} from '../professionalAvailability.js';

/**
 * "¿Quién lo hace?": el último paso para que un servicio se pueda reservar.
 *
 * Se marcan las profesionales y, con un botón, el servicio se publica (si estaba en borrador;
 * el backend exige publicarlo antes de asignarlo) y se asigna a cada una con su horario por
 * defecto (ver defaultAvailabilityMode). Si alguna asignación falla, las demás quedan hechas
 * y se avisa cuáles faltan.
 */
export default function ServiceStaffDialog({ service, professionals, fresh = false, onClose, onChanged }) {
  const current = professionalsFor(professionals, service.id).map((professional) => professional.id);
  const [chosen, setChosen] = useState(() => new Set());
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const draft = service.status === 'DRAFT';

  function toggle(id) {
    setChosen((value) => {
      const next = new Set(value);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  }

  async function confirm() {
    if (busy || chosen.size === 0) return;
    setBusy(true);
    setError('');
    let updated = service;
    const failed = [];
    try {
      if (draft) updated = await publishService(service.id);
    } catch (cause) {
      setError(cause.message || 'No pudimos publicar el servicio.');
      setBusy(false);
      return;
    }
    for (const professional of professionals.filter((item) => chosen.has(item.id))) {
      try {
        await assignProfessionalService(professional.id, service.id, defaultAvailabilityMode(professional));
      } catch {
        failed.push(professional.name);
      }
    }
    setBusy(false);
    const assigned = chosen.size - failed.length;
    await onChanged(updated, failed.length === 0 && assigned > 0
      ? `${updated.name} ya se puede reservar con ${assigned === 1 ? 'una profesional' : `${assigned} profesionales`}.`
      : '');
    if (failed.length > 0) {
      setChosen(new Set(professionals.filter((item) => failed.includes(item.name)).map((item) => item.id)));
      setError(`No pudimos asignarlo a ${failed.join(', ')}. Probá de nuevo.`);
    } else {
      onClose();
    }
  }

  const primary = draft ? 'Publicar y asignar' : 'Asignar';
  return <Dialog title="¿Quién lo hace?" busy={busy} onClose={onClose}
    description={fresh ? `${service.name} quedó guardado. Falta un paso para que las clientas lo puedan reservar.`
      : service.name}
    footer={professionals.length > 0 && <>
      <Button variant="secondary" disabled={busy} data-dialog-dismiss>
        {fresh && draft ? 'Dejar en borrador' : 'Ahora no'}
      </Button>
      <Button disabled={busy || chosen.size === 0} onClick={confirm}>
        {busy ? 'Guardando…' : primary}
      </Button>
    </>}>
    {professionals.length === 0 ? <>
      <p>Todavía no hay fichas profesionales. Creá una y después asignale este servicio.</p>
      <div className="admin-actions">
        <Button to="/admin/profesionales">Ir a Profesionales</Button>
        <Button variant="secondary" data-dialog-dismiss>Ahora no</Button>
      </div>
    </> : <>
      <fieldset className="staff-choices" disabled={busy}>
        <legend className="sr-only">Profesionales</legend>
        {professionals.map((professional) => {
          const already = current.includes(professional.id);
          return <label key={professional.id} className="staff-choice">
            <input type="checkbox" checked={already || chosen.has(professional.id)} disabled={already}
              onChange={() => toggle(professional.id)} />
            <span className="staff-choice__text">
              <strong>{professional.name}</strong>
              <small>{already ? 'Ya lo hace'
                : availabilityModeName(defaultAvailabilityMode(professional))}</small>
            </span>
          </label>;
        })}
      </fieldset>
      <p className="admin-muted">
        {draft ? 'Al publicar, las clientas lo ven en el catálogo y pueden reservarlo con quienes marques. '
          : ''}
        El horario de cada una se puede cambiar después en Profesionales.
      </p>
    </>}
    {error && <p role="alert" className="admin-alert">{error}</p>}
  </Dialog>;
}
