import { useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { getAgenda, saveAgenda } from '../../../api/agendaApi.js';
import { listServices } from '../../../api/servicesApi.js';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import Button from '../../../components/ui/Button.jsx';
import Dialog from '../components/Dialog.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import '../../../styles/admin-agenda.css';
import Toast from '../components/Toast.jsx';
import LeaveGuardDialog from '../components/LeaveGuardDialog.jsx';
import { dayRangeLabel } from '../../../utils/dates.js';

const days = ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo'];
const emptyRestriction = () => ({ id: crypto.randomUUID(), startDate: '', endDate: '',
  startTime: null, endTime: null, type: 'BLOCK', serviceIds: [] });

function RestrictionForm({ value, services, onApply, onCancel }) {
  const [draft, setDraft] = useState(value);
  const [error, setError] = useState('');
  const allDay = draft.startTime === null;
  const dirty = JSON.stringify(draft) !== JSON.stringify(value);
  const change = (field, next) => setDraft((current) => ({ ...current, [field]: next }));
  function submit(event) {
    event.preventDefault();
    if (draft.endDate < draft.startDate || (!allDay && draft.startTime >= draft.endTime)) {
      setError('Revisá el orden de las fechas y las horas.');
      return;
    }
    if (draft.type === 'ALLOW_SERVICES' && !draft.serviceIds.length) {
      setError('Seleccioná al menos un servicio publicado.');
      return;
    }
    onApply(draft);
  }
  return (
    <Dialog title={value.startDate ? 'Modificar restricción' : 'Nueva restricción'} onClose={onCancel} mobileClose={false} dirty={dirty}
      description="Los cambios se guardan al confirmar la configuración de la agenda.">
      <form className="agenda-editor" onSubmit={submit} aria-label="Configurar restricción">
        <div className="agenda-fields">
          <label className="admin-field">Desde el día<input type="date" required value={draft.startDate} data-autofocus
            onChange={(event) => change('startDate', event.target.value)} /></label>
          <label className="admin-field">Hasta el día (inclusive)<input type="date" required min={draft.startDate} value={draft.endDate}
            onChange={(event) => change('endDate', event.target.value)} /></label>
        </div>
        <label className="agenda-check"><input type="checkbox" checked={allDay} onChange={(event) => setDraft((current) => ({
          ...current, startTime: event.target.checked ? null : '09:00', endTime: event.target.checked ? null : '18:00',
        }))} /> Día completo</label>
        {!allDay && <div className="agenda-fields">
          <label className="admin-field">Hora de inicio<input type="time" required value={draft.startTime}
            onChange={(event) => change('startTime', event.target.value)} /></label>
          <label className="admin-field">Hora de fin<input type="time" required value={draft.endTime}
            onChange={(event) => change('endTime', event.target.value)} /></label>
          <p className="admin-muted">La franja se aplica a cada día del rango seleccionado.</p>
        </div>}
        <label className="admin-field">Tipo de restricción<select value={draft.type} onChange={(event) => setDraft((current) => ({
          ...current, type: event.target.value, serviceIds: [],
        }))}>
          <option value="BLOCK">Bloquear agenda</option>
          <option value="ALLOW_SERVICES">Restringir tratamientos</option>
        </select></label>
        {draft.type === 'ALLOW_SERVICES' && <fieldset>
          <legend>Servicios permitidos</legend>
          {!services.some((service) => service.status === 'PUBLISHED') && <p>No hay servicios publicados disponibles.</p>}
          {services.filter((service) => service.status === 'PUBLISHED' || draft.serviceIds.includes(service.id))
            .map((service) => <label key={service.id} className="agenda-check">
              <input type="checkbox" checked={draft.serviceIds.includes(service.id)} onChange={(event) => change('serviceIds',
                event.target.checked ? [...draft.serviceIds, service.id] : draft.serviceIds.filter((id) => id !== service.id))} />
              {service.name}{service.status !== 'PUBLISHED' ? ' (no publicado: quitar de la selección)' : ''}
            </label>)}
        </fieldset>}
        {error && <p role="alert" className="admin-alert">{error}</p>}
        <div className="admin-dialog__footer admin-dialog__footer--split">
          <Button variant="secondary" data-dialog-dismiss>Cancelar restricción</Button>
          <Button type="submit">Agregar a los cambios</Button>
        </div>
      </form>
    </Dialog>
  );
}

const emptySpecialDay = () => ({ id: crypto.randomUUID(), date: '', startTime: '09:00', endTime: '18:00' });

/** Jornada Especial: un día y horario en que solo se reservan los servicios marcados como de jornada. */
function SpecialDayForm({ value, onApply, onCancel }) {
  const [draft, setDraft] = useState(value);
  const [error, setError] = useState('');
  const dirty = JSON.stringify(draft) !== JSON.stringify(value);
  const change = (field, next) => setDraft((current) => ({ ...current, [field]: next }));
  function submit(event) {
    event.preventDefault();
    if (draft.startTime >= draft.endTime) {
      setError('La hora de inicio debe ser anterior a la de fin.');
      return;
    }
    onApply(draft);
  }
  return (
    <Dialog title={value.date ? 'Modificar jornada especial' : 'Nueva jornada especial'} onClose={onCancel} mobileClose={false}
      dirty={dirty} description="Los cambios se guardan al confirmar la configuración de la agenda.">
      <form className="agenda-editor" onSubmit={submit} aria-label="Configurar jornada especial">
        <label className="admin-field">Día<input type="date" required value={draft.date} data-autofocus
          onChange={(event) => change('date', event.target.value)} /></label>
        <div className="agenda-fields">
          <label className="admin-field">Hora de inicio<input type="time" required value={draft.startTime}
            onChange={(event) => change('startTime', event.target.value)} /></label>
          <label className="admin-field">Hora de fin<input type="time" required value={draft.endTime}
            onChange={(event) => change('endTime', event.target.value)} /></label>
        </div>
        <p className="admin-muted">Ese día solo se reservan los servicios de Jornada Especial, en bloques de su duración
          desde la hora de inicio, aunque el centro esté cerrado. Los demás servicios no se reservan en todo el día.</p>
        {error && <p role="alert" className="admin-alert">{error}</p>}
        <div className="admin-dialog__footer admin-dialog__footer--split">
          <Button variant="secondary" data-dialog-dismiss>Cancelar jornada</Button>
          <Button type="submit">Agregar a los cambios</Button>
        </div>
      </form>
    </Dialog>
  );
}

const shortDays = ['Lu', 'Ma', 'Mi', 'Ju', 'Vi', 'Sá', 'Do'];
const time = (value) => value.slice(0, 5).replace(/^0/, '');

function daySummary(slots) {
  return slots.length ? slots.map((slot) => `${time(slot.startTime)} a ${time(slot.endTime)}`).join(' · ') : 'Cerrado';
}

/**
 * Hoja "editar día" de los diseños: interruptor Abierto, franjas y días a los que copiar.
 * Trabaja sobre una copia; "Listo" la devuelve y cerrar la descarta.
 */
function DayEditor({ dayIndex, slots, onApply, onClose }) {
  const day = days[dayIndex];
  const [initial] = useState(() => slots.map((slot) => ({
    startTime: slot.startTime.slice(0, 5), endTime: slot.endTime.slice(0, 5),
  })));
  const [draft, setDraft] = useState(initial);
  const [targets, setTargets] = useState([]);
  const [error, setError] = useState('');
  const open = draft.length > 0;
  const dirty = targets.length > 0 || JSON.stringify(draft) !== JSON.stringify(initial);
  const edit = (index, field, value) => {
    setError('');
    setDraft((current) => current.map((slot, position) => position === index ? { ...slot, [field]: value } : slot));
  };
  function addSlot() {
    const last = draft.at(-1);
    setDraft((current) => [...current, last
      ? { startTime: last.endTime, endTime: last.endTime < '18:00' ? '18:00' : last.endTime }
      : { startTime: '09:00', endTime: '18:00' }]);
  }
  function submit(event) {
    event.preventDefault();
    if (draft.some((slot) => slot.startTime >= slot.endTime)) {
      setError('El inicio de cada franja debe ser anterior al fin.');
      return;
    }
    onApply(draft, targets);
  }
  return (
    <Dialog title={day} onClose={onClose} mobileClose={false} dirty={dirty}>
      <form className="day-editor" onSubmit={submit} aria-label={`Horario del ${day.toLowerCase()}`}>
        <label className="day-editor__switch">
          <input type="checkbox" role="switch" checked={open} aria-label={`${day} abierto`}
            onChange={(event) => { setError(''); setDraft(event.target.checked ? [{ startTime: '09:00', endTime: '18:00' }] : []); }} />
          Abierto
        </label>
        {open ? <fieldset>
          <legend>Horario de atención</legend>
          {draft.map((slot, index) => (
            <div className="day-editor__slot" key={index}>
              <input type="time" required value={slot.startTime} aria-label={`Inicio ${day} ${index + 1}`}
                onChange={(event) => edit(index, 'startTime', event.target.value)} />
              <span>a</span>
              <input type="time" required value={slot.endTime} aria-label={`Fin ${day} ${index + 1}`}
                onChange={(event) => edit(index, 'endTime', event.target.value)} />
              <button type="button" className="icon-button" aria-label={`Quitar franja ${day} ${index + 1}`}
                onClick={() => setDraft((current) => current.filter((_, position) => position !== index))}>
                <Icon name="close" size={18} />
              </button>
            </div>
          ))}
          <button type="button" className="day-editor__add" onClick={addSlot}>+ Agregar otra franja</button>
        </fieldset> : <p className="day-editor__closed">Este día no se toman reservas.</p>}
        <fieldset>
          <legend>Usar el mismo horario el</legend>
          <div className="day-circles">
            {days.map((other, index) => index !== dayIndex && <label key={other}>
              <input type="checkbox" aria-label={other} checked={targets.includes(index)}
                onChange={(event) => setTargets((current) =>
                  event.target.checked ? [...current, index] : current.filter((item) => item !== index))} />
              <span aria-hidden="true">{shortDays[index]}</span>
            </label>)}
          </div>
        </fieldset>
        {error && <p role="alert" className="admin-alert">{error}</p>}
        <div className="admin-dialog__footer admin-dialog__footer--stack">
          <Button type="submit">Listo</Button>
        </div>
      </form>
    </Dialog>
  );
}

function AgendaContent() {
  const [snapshot, setSnapshot] = useState(null);
  const [draft, setDraft] = useState(null);
  const [services, setServices] = useState([]);
  const [attempt, setAttempt] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [editing, setEditing] = useState(null);
  const [confirming, setConfirming] = useState(false);
  const [saving, setSaving] = useState(false);
  const [denied, setDenied] = useState(false);
  const [stale, setStale] = useState(false);
  const [editingDay, setEditingDay] = useState(null);
  const [editingSpecial, setEditingSpecial] = useState(null);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError('');
    Promise.all([getAgenda(), listServices()]).then(([next, catalogue]) => {
      if (!active) return;
      setSnapshot(next); setDraft(next.definition); setServices(catalogue); setStale(false);
    }).catch((failure) => {
      if (!active) return;
      // Un 401 lo resuelve httpClient en un solo lugar: cierra la sesión y el panel lleva al ingreso.
      if (failure.status === 403) setDenied(true);
      setError(failure.message || 'No pudimos cargar la agenda.');
    }).finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [attempt]);

  function changeDraft(next) { setDraft(next); setNotice(''); setError(''); }

  function applyDay(dayIndex, slots, targets) {
    const weekdays = [dayIndex, ...targets].map((index) => index + 1);
    changeDraft({ ...draft, weeklySlots: [
      ...draft.weeklySlots.filter((slot) => !weekdays.includes(slot.weekday)),
      ...weekdays.flatMap((weekday) => slots.map((slot) => ({ weekday, ...slot }))),
    ] });
    setEditingDay(null);
    if (targets.length) {
      setNotice(`Horario del ${days[dayIndex].toLowerCase()} copiado a ${targets.map((index) => days[index].toLowerCase()).join(', ')}. Falta guardar.`);
    }
  }
  function requestSave(event) {
    event.preventDefault();
    if (draft.weeklySlots.some((slot) => slot.startTime >= slot.endTime)) {
      setError('El inicio de cada franja debe ser anterior al fin.'); return;
    }
    setError(''); setConfirming(true);
  }
  async function confirmSave() {
    if (saving) return;
    setSaving(true); setError('');
    try {
      const next = await saveAgenda({ version: snapshot.version, definition: draft });
      setSnapshot(next); setDraft(next.definition); setConfirming(false);
      setNotice('Configuración guardada correctamente.');
    } catch (failure) {
      if (failure.status === 403) setDenied(true);
      if (failure.code === 'AGENDA_CHANGED') setStale(true);
      const fields = Object.values(failure.body?.errors || {});
      setError(fields.length ? `${failure.message}: ${fields.join('. ')}` : failure.message || 'No pudimos guardar la configuración.');
      setConfirming(false);
    } finally { setSaving(false); }
  }
  const specialDays = draft?.specialDays ?? [];
  const dirty = snapshot && JSON.stringify(draft) !== JSON.stringify(snapshot.definition);
  if (denied) return <section className="admin-page"><h1>Acceso restringido</h1><p>No tenés permisos para administrar la agenda.</p></section>;
  return (
    <section className="admin-page agenda-page" aria-busy={loading || saving}>
      <PageHeading title="Horarios del centro" description="Horario habitual y restricciones de la agenda del centro. Horas de Uruguay." />
      {loading && <p role="status">Cargando agenda…</p>}
      {error && <p role="alert" className="agenda-error admin-alert">{error}</p>}
      <Toast message={notice} onDismiss={() => setNotice('')} />
      {!loading && (!snapshot || stale) && <Button onClick={() => {
        setEditing(null); setConfirming(false); setAttempt((value) => value + 1);
      }}>Recargar agenda</Button>}
      {!loading && draft && <>
        <form onSubmit={requestSave} aria-label="Horario habitual">
          <fieldset className="admin-section" disabled={saving || confirming || Boolean(editing) || Boolean(editingSpecial) || editingDay !== null || stale}>
            <legend className="admin-section__legend">Horario habitual semanal</legend>
            <p className="admin-muted">Un día sin franjas queda cerrado. Las restricciones no amplían el horario habitual.</p>
            <ul className="hours-week">
              {days.map((day, dayIndex) => {
                const slots = draft.weeklySlots.filter((slot) => slot.weekday === dayIndex + 1);
                return <li key={day}>
                  <button type="button" className={`hours-day${slots.length ? '' : ' hours-day--closed'}`}
                    aria-label={`Editar ${day}: ${daySummary(slots)}`} onClick={() => setEditingDay(dayIndex)}>
                    <strong>{day}</strong>
                    <span className="hours-day__summary">{daySummary(slots)}</span>
                    <Icon name="chevronRight" size={18} />
                  </button>
                </li>;
              })}
            </ul>
            <div className="agenda-advance">
              <span className="agenda-advance__copy">
                <label htmlFor="minimum-advance">Reservar con anticipación</label>
                <span id="minimum-advance-help">Con 1 día se puede reservar hasta las 23:59 del día anterior; nunca para el mismo día.</span>
              </span>
              <div className="stepper">
                <button type="button" aria-label="Restar un día" disabled={Number(draft.minimumAdvanceDays) <= 1}
                  onClick={() => changeDraft({ ...draft, minimumAdvanceDays: Math.max(1, Number(draft.minimumAdvanceDays) - 1) })}>−</button>
                <input id="minimum-advance" type="number" required min="1" max="365" step="1" inputMode="numeric"
                  aria-describedby="minimum-advance-help" value={draft.minimumAdvanceDays}
                  onChange={(event) => changeDraft({ ...draft,
                    minimumAdvanceDays: event.target.value === '' ? '' : Number(event.target.value) })} />
                <span aria-hidden="true">{Number(draft.minimumAdvanceDays) === 1 ? 'día' : 'días'}</span>
                <button type="button" aria-label="Sumar un día" disabled={Number(draft.minimumAdvanceDays) >= 365}
                  onClick={() => changeDraft({ ...draft, minimumAdvanceDays: Math.min(365, Number(draft.minimumAdvanceDays) + 1) })}>+</button>
              </div>
            </div>
            <div className="admin-section__header">
              <h2>Días bloqueados y excepciones</h2>
              <Button variant="secondary" onClick={() => { setEditing(emptyRestriction()); setError(''); }}>Nueva restricción</Button>
            </div>
            {!draft.restrictions.length && <p className="admin-empty">No hay restricciones configuradas.</p>}
            <ul className="agenda-list admin-list">
              {draft.restrictions.map((restriction) => <li key={restriction.id} className="admin-card">
                <strong>{restriction.type === 'BLOCK' ? 'Agenda bloqueada' : 'Solo servicios seleccionados'}</strong>
                <p>{dayRangeLabel(restriction.startDate, restriction.endDate)} · {restriction.startTime
                  ? `${restriction.startTime.slice(0, 5)} a ${restriction.endTime.slice(0, 5)} cada día` : 'Días completos'}</p>
                {restriction.type === 'ALLOW_SERVICES' && <p>{restriction.serviceIds.map((id) =>
                  services.find((service) => service.id === id)?.name || 'Servicio no disponible').join(', ')}</p>}
                <div className="admin-actions">
                  <Button variant="secondary" onClick={() => { setEditing(restriction); setError(''); }}>Modificar restricción</Button>
                  <Button variant="ghost" onClick={() => {
                    changeDraft({ ...draft, restrictions: draft.restrictions.filter((item) => item.id !== restriction.id) });
                    if (editing?.id === restriction.id) setEditing(null);
                    setNotice('Restricción quitada de los cambios. Confirmá el guardado para aplicar la eliminación.');
                  }}>Quitar restricción</Button>
                </div>
              </li>)}
            </ul>
            <div className="admin-section__header">
              <h2>Jornada Especial</h2>
              <Button variant="secondary" onClick={() => { setEditingSpecial(emptySpecialDay()); setError(''); }}>Nueva jornada</Button>
            </div>
            <p className="admin-muted">
              {services.some((service) => service.specialDay)
                ? `Servicios de jornada: ${services.filter((service) => service.specialDay).map((service) => service.name).join(', ')}.`
                : 'Ningún servicio está marcado como de Jornada Especial. Marcalo desde Servicios.'}
            </p>
            {!specialDays.length && <p className="admin-empty">No hay jornadas especiales configuradas.</p>}
            <ul className="agenda-list agenda-list--special admin-list" aria-label="Jornadas especiales">
              {specialDays.map((day) => <li key={day.id} className="admin-card">
                <strong>Jornada especial</strong>
                <p>{dayRangeLabel(day.date)} · {day.startTime.slice(0, 5)} a {day.endTime.slice(0, 5)}</p>
                <div className="admin-actions">
                  <Button variant="secondary" onClick={() => { setEditingSpecial(day); setError(''); }}>Modificar jornada</Button>
                  <Button variant="ghost" onClick={() => {
                    changeDraft({ ...draft, specialDays: specialDays.filter((item) => item.id !== day.id) });
                    setNotice('Jornada quitada de los cambios. Confirmá el guardado para aplicar la eliminación.');
                  }}>Quitar jornada</Button>
                </div>
              </li>)}
            </ul>
            <div className={`save-bar${dirty ? ' save-bar--floating' : ''}`}>
              <span className="save-bar__status" aria-live="polite">{dirty ? 'Tenés cambios sin guardar' : 'Todo guardado'}</span>
              <Button variant="secondary" disabled={!dirty} onClick={() => {
                setDraft(snapshot.definition); setError(''); setNotice('Cambios descartados.');
              }}>Cancelar cambios</Button>
              <Button type="submit" disabled={!dirty && snapshot.version !== -1}>Revisar y guardar</Button>
            </div>
          </fieldset>
        </form>
        {editingDay !== null && <DayEditor dayIndex={editingDay}
          slots={draft.weeklySlots.filter((slot) => slot.weekday === editingDay + 1)}
          onClose={() => setEditingDay(null)}
          onApply={(slots, targets) => applyDay(editingDay, slots, targets)} />}
        {editing && <RestrictionForm key={editing.id} value={editing} services={services}
          onCancel={() => setEditing(null)} onApply={(restriction) => {
            const exists = draft.restrictions.some((item) => item.id === restriction.id);
            changeDraft({ ...draft, restrictions: exists
              ? draft.restrictions.map((item) => item.id === restriction.id ? restriction : item)
              : [...draft.restrictions, restriction] });
            setEditing(null);
          }} />}
        {editingSpecial && <SpecialDayForm key={editingSpecial.id} value={editingSpecial}
          onCancel={() => setEditingSpecial(null)} onApply={(day) => {
            const exists = specialDays.some((item) => item.id === day.id);
            changeDraft({ ...draft, specialDays: exists
              ? specialDays.map((item) => item.id === day.id ? day : item) : [...specialDays, day] });
            setEditingSpecial(null);
          }} />}
        {confirming && <Dialog title="Confirmar configuración" busy={saving} onClose={() => setConfirming(false)} mobileClose={false}
          footer={<>
            <Button variant="secondary" disabled={saving} onClick={() => setConfirming(false)}>Volver a editar</Button>
            <Button disabled={saving} onClick={confirmSave}>{saving ? 'Guardando…' : 'Confirmar y guardar'}</Button>
          </>}>
          <p>Se guardarán el horario habitual, la antelación, las restricciones y las jornadas especiales.</p>
          <p className="admin-warning">Los cambios incompatibles con reservas vigentes se rechazarán.</p>
        </Dialog>}
      </>}
      <LeaveGuardDialog dirty={Boolean(dirty) && !saving} />
    </section>
  );
}

export default function AdminAgendaPage() {
  const { isAuthenticated, role, permissions = [] } = useAuth();
  if (!isAuthenticated) return <Navigate to="/ingresar" replace />;
  if (role !== 'ADMIN' && !(role === 'COLLABORATOR' && permissions.includes('MANAGE_AGENDA'))) return <section className="admin-page"><PageHeading title="Acceso restringido"
    description="Solo administradores pueden configurar la agenda." /><Button to="/mi-cuenta">Volver a mi cuenta</Button></section>;
  return <AgendaContent />;
}
