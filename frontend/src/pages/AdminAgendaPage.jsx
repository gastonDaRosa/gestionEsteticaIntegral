import { useEffect, useRef, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';
import { getAgenda, saveAgenda } from '../api/agendaApi.js';
import { listServices } from '../api/servicesApi.js';
import PageHeading from '../components/ui/PageHeading.jsx';
import Button from '../components/ui/Button.jsx';
import '../styles/admin-agenda.css';

const days = ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo'];
const emptyRestriction = () => ({ id: crypto.randomUUID(), startDate: '', endDate: '',
  startTime: null, endTime: null, type: 'BLOCK', serviceIds: [] });

function RestrictionForm({ value, services, onApply, onCancel }) {
  const firstField = useRef(null);
  useEffect(() => { firstField.current?.focus(); }, []);
  const [draft, setDraft] = useState(value);
  const [error, setError] = useState('');
  const allDay = draft.startTime === null;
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
    <form className="agenda-editor" onSubmit={submit} aria-label="Configurar restricción">
      <h3>Configurar restricción</h3>
      <div className="agenda-fields">
        <label>Desde el día<input ref={firstField} type="date" required value={draft.startDate}
          onChange={(event) => change('startDate', event.target.value)} /></label>
        <label>Hasta el día (inclusive)<input type="date" required min={draft.startDate} value={draft.endDate}
          onChange={(event) => change('endDate', event.target.value)} /></label>
      </div>
      <label><input type="checkbox" checked={allDay} onChange={(event) => setDraft((current) => ({
        ...current, startTime: event.target.checked ? null : '09:00', endTime: event.target.checked ? null : '18:00',
      }))} /> Día completo</label>
      {!allDay && <div className="agenda-fields">
        <label>Hora de inicio<input type="time" required value={draft.startTime}
          onChange={(event) => change('startTime', event.target.value)} /></label>
        <label>Hora de fin<input type="time" required value={draft.endTime}
          onChange={(event) => change('endTime', event.target.value)} /></label>
        <p>La franja se aplica a cada día del rango seleccionado.</p>
      </div>}
      <label>Tipo de restricción<select value={draft.type} onChange={(event) => setDraft((current) => ({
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
      {error && <p role="alert">{error}</p>}
      <div className="agenda-actions">
        <Button type="submit">Agregar a los cambios</Button>
        <Button variant="secondary" onClick={onCancel}>Cancelar restricción</Button>
      </div>
      <p>Los cambios se guardan al confirmar la configuración de la agenda.</p>
    </form>
  );
}

function AgendaContent() {
  const confirmationHeading = useRef(null);
  const { endSession } = useAuth();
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
  useEffect(() => { if (confirming) confirmationHeading.current?.focus(); }, [confirming]);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError('');
    Promise.all([getAgenda(), listServices()]).then(([next, catalogue]) => {
      if (!active) return;
      setSnapshot(next); setDraft(next.definition); setServices(catalogue); setStale(false);
    }).catch((failure) => {
      if (!active) return;
      if (failure.status === 401) endSession();
      if (failure.status === 403) setDenied(true);
      setError(failure.message || 'No pudimos cargar la agenda.');
    }).finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [attempt, endSession]);

  function changeDraft(next) { setDraft(next); setNotice(''); setError(''); }
  function changeSlot(index, field, value) {
    changeDraft({ ...draft, weeklySlots: draft.weeklySlots.map((slot, position) =>
      position === index ? { ...slot, [field]: value } : slot) });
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
      if (failure.status === 401) endSession();
      if (failure.status === 403) setDenied(true);
      if (failure.code === 'AGENDA_CHANGED') setStale(true);
      const fields = Object.values(failure.body?.errors || {});
      setError(fields.length ? `${failure.message}: ${fields.join('. ')}` : failure.message || 'No pudimos guardar la configuración.');
      setConfirming(false);
    } finally { setSaving(false); }
  }
  const dirty = snapshot && JSON.stringify(draft) !== JSON.stringify(snapshot.definition);
  if (denied) return <section><h1>Acceso restringido</h1><p>No tenés permisos para administrar la agenda.</p></section>;
  return (
    <section className="container page-section agenda-page" aria-busy={loading || saving}>
      <PageHeading title="Configurar disponibilidad" description="Horario habitual y restricciones de la agenda del centro. Horas de Uruguay." />
      {loading && <p role="status">Cargando agenda…</p>}
      {error && <p role="alert" className="agenda-error">{error}</p>}
      {notice && <p role="status">{notice}</p>}
      {!loading && (!snapshot || stale) && <Button onClick={() => {
        setEditing(null); setConfirming(false); setAttempt((value) => value + 1);
      }}>Recargar agenda</Button>}
      {!loading && draft && <>
        <form onSubmit={requestSave} aria-label="Horario habitual">
          <fieldset disabled={saving || confirming || Boolean(editing) || stale}>
            <legend>Horario habitual semanal</legend>
            <p>Un día sin franjas queda cerrado. Las restricciones no amplían el horario habitual.</p>
            <div className="agenda-week">
            {days.map((day, dayIndex) => <div className="agenda-day" key={day}>
              <h3>{day}</h3>
              {!draft.weeklySlots.some((slot) => slot.weekday === dayIndex + 1) && <p>Sin atención</p>}
              {draft.weeklySlots.map((slot, index) => slot.weekday === dayIndex + 1 && <div className="agenda-fields" key={index}>
                <label>Inicio {day} {index + 1}<input type="time" required value={slot.startTime.slice(0, 5)}
                  onChange={(event) => changeSlot(index, 'startTime', event.target.value)} /></label>
                <label>Fin {day} {index + 1}<input type="time" required value={slot.endTime.slice(0, 5)}
                  onChange={(event) => changeSlot(index, 'endTime', event.target.value)} /></label>
                <Button variant="secondary" onClick={() => changeDraft({ ...draft,
                  weeklySlots: draft.weeklySlots.filter((_, position) => position !== index) })}>Quitar franja {day} {index + 1}</Button>
              </div>)}
              <Button variant="secondary" onClick={() => changeDraft({ ...draft,
                weeklySlots: [...draft.weeklySlots, { weekday: dayIndex + 1, startTime: '09:00', endTime: '18:00' }] })}>Agregar horario de atención {day}</Button>
            </div>)}
            </div>
            <label>Antelación mínima (días calendario)<input type="number" required min="1" max="365" step="1"
              value={draft.minimumAdvanceDays} onChange={(event) => changeDraft({ ...draft,
                minimumAdvanceDays: event.target.value === '' ? '' : Number(event.target.value) })} /></label>
            <p>Con 1 día se permite reservar hasta las 23:59 del día anterior; nunca para el mismo día.</p>
            <h2>Restricciones</h2>
            {!draft.restrictions.length && <p>No hay restricciones configuradas.</p>}
            <ul className="agenda-list">
              {draft.restrictions.map((restriction) => <li key={restriction.id}>
                <strong>{restriction.type === 'BLOCK' ? 'Agenda bloqueada' : 'Solo servicios seleccionados'}</strong>
                <p>{restriction.startDate} al {restriction.endDate} · {restriction.startTime
                  ? `${restriction.startTime.slice(0, 5)} a ${restriction.endTime.slice(0, 5)} cada día` : 'Días completos'}</p>
                {restriction.type === 'ALLOW_SERVICES' && <p>{restriction.serviceIds.map((id) =>
                  services.find((service) => service.id === id)?.name || 'Servicio no disponible').join(', ')}</p>}
                <Button variant="secondary" onClick={() => { setEditing(restriction); setError(''); }}>Modificar restricción</Button>
                <Button variant="secondary" onClick={() => {
                  changeDraft({ ...draft, restrictions: draft.restrictions.filter((item) => item.id !== restriction.id) });
                  if (editing?.id === restriction.id) setEditing(null);
                  setNotice('Restricción quitada de los cambios. Confirmá el guardado para aplicar la eliminación.');
                }}>Quitar restricción</Button>
              </li>)}
            </ul>
            <Button variant="secondary" onClick={() => { setEditing(emptyRestriction()); setError(''); }}>Nueva restricción</Button>
            <div className="agenda-actions">
              <Button type="submit" disabled={!dirty && snapshot.version !== -1}>Revisar y guardar</Button>
              <Button variant="secondary" disabled={!dirty} onClick={() => {
                setDraft(snapshot.definition); setError(''); setNotice('Cambios descartados.');
              }}>Cancelar cambios</Button>
            </div>
          </fieldset>
        </form>
        {editing && <RestrictionForm key={editing.id} value={editing} services={services}
          onCancel={() => setEditing(null)} onApply={(restriction) => {
            const exists = draft.restrictions.some((item) => item.id === restriction.id);
            changeDraft({ ...draft, restrictions: exists
              ? draft.restrictions.map((item) => item.id === restriction.id ? restriction : item)
              : [...draft.restrictions, restriction] });
            setEditing(null);
          }} />}
        {confirming && <section className="agenda-confirm" aria-label="Confirmar configuración">
          <h2 ref={confirmationHeading} tabIndex={-1}>Confirmar configuración</h2>
          <p>Se guardarán el horario habitual, la antelación y las restricciones. Los cambios incompatibles con reservas vigentes se rechazarán.</p>
          <div className="agenda-actions">
            <Button disabled={saving} onClick={confirmSave}>{saving ? 'Guardando…' : 'Confirmar y guardar'}</Button>
            <Button variant="secondary" disabled={saving} onClick={() => setConfirming(false)}>Volver a editar</Button>
          </div>
        </section>}
      </>}
    </section>
  );
}

export default function AdminAgendaPage() {
  const { isAuthenticated, role, permissions = [] } = useAuth();
  if (!isAuthenticated) return <Navigate to="/ingresar" replace />;
  if (role !== 'ADMIN' && !(role === 'COLLABORATOR' && permissions.includes('MANAGE_AGENDA'))) return <section><PageHeading title="Acceso restringido"
    description="Solo administradores pueden configurar la agenda." /><Button to="/mi-cuenta">Volver a mi cuenta</Button></section>;
  return <AgendaContent />;
}
