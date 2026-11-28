import { useCallback, useEffect, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { listServices } from '../../../api/servicesApi.js';
import { getAgenda } from '../../../api/agendaApi.js';
import {
  addProfessionalWeeklySlot, assignProfessionalService, changeProfessionalServiceMode,
  createProfessional, deleteProfessionalWeeklySlot, listEligibleStaff, listProfessionals,
  removeProfessionalService,
  setProfessionalWeeklySlotEnabled, updateProfessionalWeeklySlot,
} from '../../../api/professionalsApi.js';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import Button from '../../../components/ui/Button.jsx';
import ProfessionalOfferingCard from '../components/ProfessionalOfferingCard.jsx';
import Dialog from '../components/Dialog.jsx';
import FilterChips from '../components/FilterChips.jsx';
import { availabilityModeName, defaultAvailabilityMode } from '../professionalAvailability.js';
import { businessDate } from '../../../utils/dates.js';
import useConfirm from '../useConfirm.js';
import '../../../styles/admin-professionals.css';

const days = ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo'];

/** "Lunes 09:00–17:00, Martes 09:00–13:00": las franjas del centro en una línea. */
function centerSummary(slots) {
  return slots.map((slot) => `${days[slot.weekday - 1]} ${slot.startTime.slice(0, 5)}–${slot.endTime.slice(0, 5)}`)
    .join(', ');
}

function ProfessionalConfiguration({ isAdmin }) {
  const [professionals, setProfessionals] = useState([]);
  const [eligibleStaff, setEligibleStaff] = useState([]);
  const [services, setServices] = useState([]);
  const [agenda, setAgenda] = useState(null);
  const [selectedId, setSelectedId] = useState('');
  const [editingGeneralSlot, setEditingGeneralSlot] = useState(null);
  const [creating, setCreating] = useState(false);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [denied, setDenied] = useState(false);
  const [confirm, confirmDialog] = useConfirm();

  const load = useCallback(async () => {
    const [nextProfessionals, nextStaff, nextServices, nextAgenda] = await Promise.all([
      listProfessionals(), isAdmin ? listEligibleStaff() : [],
      isAdmin ? listServices() : [], getAgenda(),
    ]);
    setProfessionals(nextProfessionals);
    setEligibleStaff(nextStaff);
    setServices(nextServices);
    setAgenda(nextAgenda);
    setSelectedId((current) => nextProfessionals.some((item) => item.id === current)
      ? current : (nextProfessionals[0]?.id || ''));
  }, [isAdmin]);

  useEffect(() => {
    let active = true;
    load().catch((failure) => {
      if (!active) return;
      // Un 401 lo resuelve httpClient en un solo lugar: cierra la sesión y el panel lleva al ingreso.
      if (failure.status === 403) setDenied(true);
      setError(failure.message || 'No pudimos cargar los profesionales.');
    }).finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [load]);

  async function perform(action, success) {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const result = await action();
      await load();
      setNotice(success);
      return { saved: true, result };
    } catch (failure) {
      if (failure.status === 403) setDenied(true);
      setError(failure.message || 'No pudimos guardar los cambios.');
      return { saved: false, error: failure.message || 'No pudimos guardar los cambios.' };
    } finally {
      setBusy(false);
    }
  }

  const selected = professionals.find((item) => item.id === selectedId);
  const currentDefaultDate = businessDate();
  const availableServices = services.filter((service) => service.status === 'PUBLISHED'
    && !selected?.services.some((offering) => offering.serviceId === service.id && offering.enabled));

  async function register(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    const { saved, result } = await perform(
      () => createProfessional({ userId: data.get('userId'), name: data.get('name').trim() }),
      'Ficha profesional creada. Ahora asigná sus servicios.');
    if (saved) {
      setSelectedId(result.id);
      setCreating(false);
      form.reset();
    }
  }

  async function assign(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    const { saved, result } = await perform(
      () => assignProfessionalService(selectedId, data.get('serviceId'), defaultAvailabilityMode(selected)),
      `Servicio asignado: se reserva «${availabilityModeName(defaultAvailabilityMode(selected)).toLowerCase()}». `
        + 'Lo podés cambiar en su tarjeta.');
    if (saved) {
      form.reset();
      setTimeout(() => document.getElementById('offering-' + result.id)?.scrollIntoView?.({
        behavior: 'smooth', block: 'start',
      }), 0);
    }
  }

  function changeMode(offering, availabilityMode) {
    const leavingOwnHours = offering.availabilityMode === 'SPECIFIC_WINDOWS'
      && availabilityMode !== 'SPECIFIC_WINDOWS';
    return perform(() => changeProfessionalServiceMode(selectedId, offering.id, availabilityMode),
      leavingOwnHours
        ? 'Tipo de horario actualizado. Las franjas propias se conservaron inactivas.'
        : 'Tipo de horario actualizado.');
  }

  function removeService(offering) {
    return perform(() => removeProfessionalService(selectedId, offering.id),
      'Servicio quitado del profesional. Sus horarios quedaron guardados e inactivos.');
  }

  async function addGeneralHours(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    const payload = {
      weekday: Number(data.get('weekday')),
      startTime: data.get('startTime'),
      endTime: data.get('endTime'),
      effectiveFrom: data.get('effectiveFrom'),
      effectiveUntil: data.get('effectiveUntil') || null,
    };
    const action = editingGeneralSlot
      ? () => updateProfessionalWeeklySlot(selectedId, editingGeneralSlot.id, payload)
      : () => addProfessionalWeeklySlot(selectedId, payload);
    const { saved } = await perform(action,
      editingGeneralSlot ? 'Horario habitual actualizado.' : 'Horario habitual agregado.');
    if (saved) {
      setEditingGeneralSlot(null);
      form.reset();
    }
  }

  function toggleGeneralSlot(slot) {
    perform(() => setProfessionalWeeklySlotEnabled(selectedId, slot.id, !slot.enabled),
      slot.enabled ? 'Horario habitual desactivado.' : 'Horario habitual reactivado.');
  }

  async function deleteGeneralSlot(slot) {
    const confirmed = await confirm({
      title: 'Borrar horario habitual', confirmLabel: 'Borrar horario', danger: true,
      message: 'El horario se borra de este profesional. Esta acción no se puede deshacer.',
    });
    if (!confirmed) return;
    const { saved } = await perform(() => deleteProfessionalWeeklySlot(selectedId, slot.id),
      'Horario habitual borrado.');
    if (saved && editingGeneralSlot?.id === slot.id) setEditingGeneralSlot(null);
  }

  if (denied) return <p role="alert">No tenés permisos para gestionar estos horarios.</p>;
  return <section className="admin-page professional-config">
    <div className="admin-page-header">
      <PageHeading title={isAdmin ? 'Profesionales y servicios' : 'Mis horarios profesionales'}
        description={isAdmin
          ? 'Asigná servicios y administrá los horarios de cada profesional.'
          : 'Coordiná las franjas de los servicios que ofrecés.'} />
      {isAdmin && !loading && <Button onClick={() => setCreating(true)} disabled={busy}>Nueva ficha</Button>}
    </div>
    {loading && <p role="status">Cargando configuración…</p>}
    {error && <p className="professional-error" role="alert">{error}</p>}
    {notice && <p role="status">{notice}</p>}
    {confirmDialog}
    {!loading && <>
      {isAdmin && creating && <Dialog title="Nueva ficha profesional" busy={busy} onClose={() => setCreating(false)}
        description="Vinculá una cuenta del personal para poder asignarle servicios y horarios.">
        {eligibleStaff.length === 0
          ? <p>No hay cuentas Admin o Colaborador sin ficha. Creá la cuenta en Usuarios y roles.</p>
          : <form className="professional-create" onSubmit={register} aria-label="Nueva ficha profesional">
            <label className="admin-field">Cuenta
              <select name="userId" required defaultValue="" disabled={busy} data-autofocus>
                <option value="" disabled>Elegí una cuenta</option>
                {eligibleStaff.map((account) => <option key={account.userId} value={account.userId}>
                  {account.email || account.phone} ({account.role === 'ADMIN' ? 'Admin' : 'Colaborador'})
                </option>)}
              </select>
            </label>
            <label className="admin-field">Nombre visible del profesional
              <input name="name" type="text" maxLength="150" required disabled={busy} />
            </label>
            <div className="admin-dialog__footer admin-dialog__footer--split">
              <Button variant="secondary" data-dialog-dismiss disabled={busy}>Cancelar</Button>
              <Button type="submit" disabled={busy}>Crear ficha</Button>
            </div>
          </form>}
      </Dialog>}

      <div className="professional-panel">
        <h2>Horarios y servicios por profesional</h2>
        {professionals.length === 0
          ? <p>{isAdmin ? 'Primero creá una ficha profesional con «Nueva ficha».'
            : 'Todavía no tenés una ficha profesional vinculada. Consultá al administrador.'}</p>
          : <>
            {isAdmin ? <FilterChips label="Profesional" value={selectedId}
              options={professionals.map((item) => ({ value: item.id, label: item.name }))}
              onChange={(id) => { if (!busy) { setSelectedId(id); setEditingGeneralSlot(null); } }} />
              : <h3>{selected?.name}</h3>}
            <p className="professional-center-hours">
              {agenda?.definition?.weeklySlots?.length > 0
                ? <>Horario del centro: {centerSummary(agenda.definition.weeklySlots)}.</>
                : 'El centro aún no tiene franjas habituales configuradas.'}
              {isAdmin && <> <Link to="/admin/agenda">Configurar agenda del centro</Link></>}
            </p>

            {isAdmin && <form className="professional-inline-form" onSubmit={assign}>
              <h3>Asignar otro servicio a {selected?.name}</h3>
              <label>Servicio publicado
                <select name="serviceId" defaultValue="" required
                  disabled={busy || availableServices.length === 0}>
                  <option value="" disabled>Elegí un servicio</option>
                  {availableServices.map((service) => <option key={service.id} value={service.id}>
                    {service.name} ({service.durationMinutes} min)
                  </option>)}
                </select>
              </label>
              <p className="professional-hint">
                Se reserva «{availabilityModeName(defaultAvailabilityMode(selected)).toLowerCase()}»
                {defaultAvailabilityMode(selected) === 'GENERAL' ? ', porque tiene horario habitual' : ''}.
                Después lo podés cambiar en la tarjeta del servicio.
              </p>
              <Button type="submit" disabled={busy || availableServices.length === 0}>
                Asignar servicio
              </Button>
            </form>}

            <div className="professional-offerings" aria-label={'Servicios de ' + selected?.name}>
              {selected?.services.filter((offering) => offering.enabled).length === 0
                ? <p>{isAdmin ? 'Todavía no hay servicios asignados.' : 'El administrador aún no te asignó servicios.'}</p>
                : selected?.services.filter((offering) => offering.enabled).map((offering) => <ProfessionalOfferingCard key={offering.id}
                  professionalId={selected.id} offering={offering} busy={busy}
                  perform={perform} changeMode={changeMode}
                  removeService={isAdmin ? removeService : undefined} />)}
            </div>

            <div className="professional-inline-form">
              <h3>Horario habitual de {selected?.name}</h3>
              <p>Estas franjas pertenecen solo a este profesional y se aplican a sus servicios marcados «En su horario de siempre».</p>
              {selected?.weeklySlots.length > 0 && <ul className="professional-slot-list" aria-label="Horario habitual">
                {selected.weeklySlots.map((slot) => <li key={slot.id}>
                  <span>{days[slot.weekday - 1]} {slot.startTime.slice(0, 5)}–{slot.endTime.slice(0, 5)}
                    {' · desde '}{slot.effectiveFrom}{slot.effectiveUntil ? ' hasta ' + slot.effectiveUntil : ''}
                    {' · '}{slot.enabled ? 'Activo' : 'Inactivo'}</span>
                  <div className="professional-slot-actions">
                    <Button type="button" disabled={busy} onClick={() => setEditingGeneralSlot(slot)}>Editar</Button>
                    <Button type="button" disabled={busy} onClick={() => toggleGeneralSlot(slot)}>
                      {slot.enabled ? 'Desactivar' : 'Reactivar'}
                    </Button>
                    <Button type="button" variant="secondary" disabled={busy}
                      onClick={() => deleteGeneralSlot(slot)}>Borrar</Button>
                  </div>
                </li>)}
              </ul>}
              <form key={editingGeneralSlot?.id || selectedId} className="professional-inline-form"
                onSubmit={addGeneralHours}>
                <div className="professional-fields">
                  <label>Día
                    <select name="weekday" defaultValue={editingGeneralSlot?.weekday || 1} disabled={busy}>
                      {days.map((day, index) => <option key={day} value={index + 1}>{day}</option>)}
                    </select>
                  </label>
                  <label>Hora de inicio<input name="startTime" type="time" required disabled={busy}
                    defaultValue={editingGeneralSlot?.startTime?.slice(0, 5) || ''} /></label>
                  <label>Hora de fin<input name="endTime" type="time" required disabled={busy}
                    defaultValue={editingGeneralSlot?.endTime?.slice(0, 5) || ''} /></label>
                  <label>Vigente desde<input name="effectiveFrom" type="date" required disabled={busy}
                    defaultValue={editingGeneralSlot?.effectiveFrom || currentDefaultDate} /></label>
                  <label>Vigente hasta (opcional; vacío = sin vencimiento)
                    <input name="effectiveUntil" type="date" disabled={busy}
                      defaultValue={editingGeneralSlot?.effectiveUntil || ''} />
                  </label>
                </div>
                <Button type="submit" disabled={busy}>
                  {editingGeneralSlot ? 'Guardar horario habitual' : 'Agregar horario habitual'}
                </Button>
                {editingGeneralSlot && <Button type="button" variant="secondary"
                  onClick={() => setEditingGeneralSlot(null)}>Cancelar edición</Button>}
              </form>
            </div>
          </>}
      </div>
    </>}
  </section>;
}

export default function AdminProfessionalsPage() {
  const { isAuthenticated, role } = useAuth();
  if (!isAuthenticated) return <Navigate to="/ingresar" replace />;
  if (role !== 'ADMIN' && role !== 'COLLABORATOR') return <section className="admin-page">
    <PageHeading title="Acceso restringido" description="Solo el personal puede gestionar horarios." />
    <Button to="/mi-cuenta">Volver a mi cuenta</Button>
  </section>;
  return <ProfessionalConfiguration isAdmin={role === 'ADMIN'} />;
}
