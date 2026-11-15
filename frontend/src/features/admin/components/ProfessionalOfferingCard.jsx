import { useState } from 'react';
import Button from '../../../components/ui/Button.jsx';
import { businessDate } from '../../../utils/dates.js';
import useConfirm from '../useConfirm.js';
import {
  addServiceDatedWindow, addServiceWeeklyWindow,
  deleteServiceDatedWindow, deleteServiceWeeklyWindow,
  publishServiceDatedWindow, publishServiceWeeklyWindow,
  updateServiceDatedWindow, updateServiceWeeklyWindow,
} from '../../../api/professionalsApi.js';

const days = ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo'];
const occurrenceNames = ['Primer', 'Segundo', 'Tercer', 'Cuarto', 'Quinto'];
const modeNames = {
  CENTER_HOURS: 'Horario del centro',
  GENERAL: 'Horario habitual del profesional',
  SPECIFIC_WINDOWS: 'Horario propio del servicio',
};
function emptyDraft() {
  return {
    weekday: '1', weekOfMonth: '1', date: '', startTime: '', endTime: '',
    effectiveFrom: businessDate(), effectiveUntil: '',
  };
}

function draftFromRecurring(window) {
  return {
    weekday: String(window.weekday), weekOfMonth: String(window.weekOfMonth || 1),
    date: '', startTime: window.startTime.slice(0, 5),
    endTime: window.endTime.slice(0, 5), effectiveFrom: window.effectiveFrom,
    effectiveUntil: window.effectiveUntil || '',
  };
}

export default function ProfessionalOfferingCard({ professionalId, offering, busy, perform, changeMode, removeService }) {
  const initialWindow = offering.weeklyWindows?.length === 1 && !offering.datedWindows?.length
    ? offering.weeklyWindows[0] : null;
  const [kind, setKind] = useState(() => initialWindow?.weekOfMonth ? 'monthly' : 'weekly');
  const [confirm, confirmDialog] = useConfirm();
  const [editing, setEditing] = useState(() => initialWindow
    ? { kind: initialWindow.weekOfMonth ? 'monthly' : 'weekly', id: initialWindow.id } : null);
  const [draft, setDraft] = useState(() => initialWindow ? draftFromRecurring(initialWindow) : emptyDraft());
  const [saveFeedback, setSaveFeedback] = useState('');
  const weekly = offering.weeklyWindows || [];
  const dated = offering.datedWindows || [];

  function reset() {
    setEditing(null);
    setDraft(emptyDraft());
    setSaveFeedback('');
  }

  function startDatedWindow() {
    reset();
    setKind('dated');
  }

  function editWindow(windowKind, window) {
    const nextKind = windowKind === 'weekly' && window.weekOfMonth ? 'monthly' : windowKind;
    setKind(nextKind);
    setEditing({ kind: nextKind, id: window.id });
    setSaveFeedback('');
    setDraft(windowKind === 'weekly'
      ? draftFromRecurring(window)
      : {
        ...emptyDraft(), date: window.startsAt.slice(0, 10),
        startTime: window.startsAt.slice(11, 16), endTime: window.endsAt.slice(11, 16),
      });
  }

  async function save(event) {
    event.preventDefault();
    const data = kind !== 'dated'
      ? {
        weekday: Number(draft.weekday), startTime: draft.startTime, endTime: draft.endTime,
        weekOfMonth: kind === 'monthly' ? Number(draft.weekOfMonth) : null,
        effectiveFrom: draft.effectiveFrom, effectiveUntil: draft.effectiveUntil || null,
      }
      : {
        startsAt: draft.date + 'T' + draft.startTime,
        endsAt: draft.date + 'T' + draft.endTime,
      };
    let action;
    if (kind !== 'dated') {
      action = editing
        ? () => updateServiceWeeklyWindow(professionalId, offering.id, editing.id, data)
        : () => addServiceWeeklyWindow(professionalId, offering.id, data);
    } else {
      action = editing
        ? () => updateServiceDatedWindow(professionalId, offering.id, editing.id, data)
        : () => addServiceDatedWindow(professionalId, offering.id, data);
    }
    const { saved, result, error } = await perform(action,
      editing ? 'Horario actualizado.' : 'Horario agregado al servicio.');
    if (saved) {
      setEditing({ kind, id: result.id });
      setSaveFeedback('Horario guardado correctamente.');
    } else {
      setSaveFeedback(error || 'No se pudo guardar el horario.');
    }
  }

  function setPublished(windowKind, window, published) {
    const action = windowKind === 'weekly'
      ? () => publishServiceWeeklyWindow(professionalId, offering.id, window.id, published)
      : () => publishServiceDatedWindow(professionalId, offering.id, window.id, published);
    perform(action, published ? 'Horario reactivado.' : 'Horario desactivado.');
  }

  async function deleteWindow(windowKind, window) {
    const confirmed = await confirm({
      title: 'Borrar franja', confirmLabel: 'Borrar franja', danger: true,
      message: 'La franja se borra de este servicio. Esta acción no se puede deshacer.',
    });
    if (!confirmed) return;
    const action = windowKind === 'weekly'
      ? () => deleteServiceWeeklyWindow(professionalId, offering.id, window.id)
      : () => deleteServiceDatedWindow(professionalId, offering.id, window.id);
    const { saved, error } = await perform(action, 'Franja borrada.');
    if (saved) {
      if (editing?.id === window.id) reset();
      setSaveFeedback('La franja se borró de este servicio.');
    } else {
      setSaveFeedback(error || 'No se pudo borrar la franja.');
    }
  }

  function update(field, value) {
    setDraft((current) => ({ ...current, [field]: value }));
  }

  return <article className="professional-offering" id={'offering-' + offering.id}
    aria-label={'Servicio ' + offering.serviceName}>
    <div className="professional-offering-header">
      <h3>{offering.serviceName}</h3>
      {removeService && <button type="button" className="professional-remove"
        disabled={busy} onClick={() => removeService(offering)}>Quitar servicio</button>}
    </div>
    {!offering.enabled && <p>Servicio deshabilitado.</p>}
    <label>Tipo de horario de {offering.serviceName}
      <select value={offering.availabilityMode} disabled={busy || !offering.enabled}
        onChange={(event) => changeMode(offering, event.target.value)}>
        <option value="CENTER_HOURS">Horario del centro</option>
        <option value="GENERAL">Horario habitual del profesional</option>
        <option value="SPECIFIC_WINDOWS">Horario propio del servicio</option>
      </select>
    </label>
    <p>Configuración actual: {modeNames[offering.availabilityMode]}.</p>
    {offering.availabilityMode === 'CENTER_HOURS'
      && <p>Este servicio toma las franjas vigentes del centro.</p>}
    {offering.availabilityMode === 'GENERAL'
      && <p>Este servicio usa las franjas habituales compartidas del profesional.</p>}

    {(weekly.length > 0 || dated.length > 0) && <div>
      <h4>Horarios de este servicio</h4>
      <ul className="professional-window-list">
        {weekly.map((window) => <li key={window.id}>
          <span>{window.weekOfMonth
            ? `${occurrenceNames[window.weekOfMonth - 1]} ${days[window.weekday - 1].toLowerCase()} del mes`
            : `Cada semana · ${days[window.weekday - 1]}`}
            {' '}{window.startTime.slice(0, 5)}–{window.endTime.slice(0, 5)}
            {' · desde '}{window.effectiveFrom}
            {window.effectiveUntil ? ' hasta ' + window.effectiveUntil : ''}
            {' · '}{window.published ? 'Activo' : 'Inactivo'}
          </span>
          {offering.availabilityMode === 'SPECIFIC_WINDOWS' && <>
            <Button type="button" disabled={busy}
              onClick={() => editWindow('weekly', window)}>Editar</Button>
            <Button type="button" disabled={busy}
              onClick={() => setPublished('weekly', window, !window.published)}>
              {window.published ? 'Desactivar' : 'Reactivar'}
            </Button>
            <Button type="button" variant="secondary" disabled={busy}
              onClick={() => deleteWindow('weekly', window)}>Borrar</Button>
          </>}
        </li>)}
        {dated.map((window) => <li key={window.id}>
          <span>{window.startsAt.slice(0, 10)} {window.startsAt.slice(11, 16)}
            {'–'}{window.endsAt.slice(11, 16)}
            {' · '}{window.published ? 'Activo' : 'Inactivo'}
          </span>
          {offering.availabilityMode === 'SPECIFIC_WINDOWS' && <>
            <Button type="button" disabled={busy}
              onClick={() => editWindow('dated', window)}>Editar</Button>
            <Button type="button" disabled={busy}
              onClick={() => setPublished('dated', window, !window.published)}>
              {window.published ? 'Desactivar' : 'Reactivar'}
            </Button>
            <Button type="button" variant="secondary" disabled={busy}
              onClick={() => deleteWindow('dated', window)}>Borrar</Button>
          </>}
        </li>)}
      </ul>
      {offering.availabilityMode !== 'SPECIFIC_WINDOWS'
        && <p>Estas franjas propias están guardadas e inactivas. Volvé al horario propio para recuperarlas.</p>}
    </div>}

    {offering.enabled && offering.availabilityMode === 'SPECIFIC_WINDOWS' && <form
      className="professional-inline-form" onSubmit={save}
      onInvalid={() => setSaveFeedback('Completá los campos obligatorios, incluidas las horas de inicio y fin.')}>
      <h4>{editing ? 'Editar horario de ' : 'Agregar horario para '}{offering.serviceName}</h4>
      <label>Tipo de franja
        <select value={kind} disabled={busy || editing?.kind === 'dated'} onChange={(event) => {
          setKind(event.target.value);
          if (!editing) setDraft(emptyDraft());
          setSaveFeedback('');
        }}>
          <option value="weekly">Semanal</option>
          <option value="monthly">Mensual</option>
          <option value="dated" disabled={Boolean(editing)}>Fecha puntual</option>
        </select>
      </label>
      <div className="professional-fields">
        {kind !== 'dated' ? <>
          <label>Día
            <select value={draft.weekday} disabled={busy}
              onChange={(event) => update('weekday', event.target.value)}>
              {days.map((day, index) => <option key={day} value={index + 1}>{day}</option>)}
            </select>
          </label>
          {kind === 'monthly' && <label>Aparición del día en el mes
            <select value={draft.weekOfMonth} disabled={busy}
              onChange={(event) => update('weekOfMonth', event.target.value)}>
              {occurrenceNames.map((name, index) => <option key={name} value={index + 1}>
                {name} {days[Number(draft.weekday) - 1].toLowerCase()}{index === 4 ? ' (si existe)' : ''}
              </option>)}
            </select>
          </label>}
          <label>Vigente desde<input type="date" required value={draft.effectiveFrom} disabled={busy}
            onChange={(event) => update('effectiveFrom', event.target.value)} /></label>
          <label>Vigente hasta (opcional; vacío = sin vencimiento)<input type="date" value={draft.effectiveUntil} disabled={busy}
            onChange={(event) => update('effectiveUntil', event.target.value)} /></label>
        </> : <label>Fecha<input type="date" required value={draft.date} disabled={busy}
          onChange={(event) => update('date', event.target.value)} /></label>}
        <label>Hora de inicio<input type="time" required value={draft.startTime} disabled={busy}
          onChange={(event) => update('startTime', event.target.value)} /></label>
        <label>Hora de fin<input type="time" required value={draft.endTime} disabled={busy}
          onChange={(event) => update('endTime', event.target.value)} /></label>
      </div>
      <Button type="submit" disabled={busy}>Guardar horario</Button>
      {editing && <Button type="button" variant="secondary" onClick={reset}>Agregar otra franja</Button>}
      {kind !== 'dated' && <Button type="button" variant="secondary" disabled={busy}
        onClick={startDatedWindow}>Agregar fecha puntual</Button>}
      {saveFeedback && <p role={saveFeedback.startsWith('Horario guardado') ? 'status' : 'alert'}>
        {saveFeedback}
      </p>}
    </form>}
    {confirmDialog}
  </article>;
}
