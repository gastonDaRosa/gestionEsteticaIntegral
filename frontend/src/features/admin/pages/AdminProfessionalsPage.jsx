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
import StatusBadge from '../components/StatusBadge.jsx';
import TabList from '../components/TabList.jsx';
import { availabilityModeName, centerSummary, defaultAvailabilityMode } from '../professionalAvailability.js';
import { businessDate } from '../../../utils/dates.js';
import useConfirm from '../useConfirm.js';
import '../../../styles/admin-professionals.css';

const days = ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo'];

/** "Lunes 09:00–17:00, Martes 09:00–13:00": las franjas del centro en una línea. */
/** "2026-01-01" -> "1 ene 2026", sin depender de la zona horaria. */
function formatSlotDate(value) {
  const [year, month, day] = value.split('-').map(Number);
  return new Intl.DateTimeFormat('es-UY', { day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC' })
    .format(new Date(Date.UTC(year, month - 1, day))).replace('.', '');
}

function ProfessionalConfiguration({ isAdmin }) {
  const [professionals, setProfessionals] = useState([]);
  const [eligibleStaff, setEligibleStaff] = useState([]);
  const [services, setServices] = useState([]);
  const [agenda, setAgenda] = useState(null);
  const [selectedId, setSelectedId] = useState('');
  // Franja habitual en el modal: undefined cerrado, null nueva, objeto en edición.
  const [editingGeneralSlot, setEditingGeneralSlot] = useState(undefined);
  // La colaboradora entra a ver su horario; la administradora, a repartir servicios.
  const [tab, setTab] = useState(isAdmin ? 'services' : 'hours');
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
  const activeOfferings = selected?.services.filter((offering) => offering.enabled) ?? [];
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
      setEditingGeneralSlot(undefined);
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
    if (saved && editingGeneralSlot?.id === slot.id) setEditingGeneralSlot(undefined);
  }

  const modalOpen = creating || editingGeneralSlot !== undefined;
  const modalError = error && <p className="admin-alert" role="alert">{error}</p>;

  if (denied) return <p role="alert">No tenés permisos para gestionar estos horarios.</p>;
  return <section className="admin-page professional-config">
    <div className="admin-page-header">
      <PageHeading title={isAdmin ? 'Profesionales y servicios' : 'Mis horarios'}
        description={isAdmin
          ? 'Asigná servicios y administrá los horarios de cada profesional.'
          : 'Cuándo atendés y en qué horario se reserva cada uno de tus servicios.'} />
      {isAdmin && !loading && <Button onClick={() => { setError(''); setCreating(true); }} disabled={busy}>Nueva ficha</Button>}
    </div>
    {loading && <p role="status">Cargando configuración…</p>}
    {/* Con un modal abierto, el error se muestra dentro del modal, donde está la persona. */}
    {error && !modalOpen && <p className="professional-error" role="alert">{error}</p>}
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
            {modalError}
            <div className="admin-dialog__footer admin-dialog__footer--split">
              <Button variant="secondary" data-dialog-dismiss disabled={busy}>Cancelar</Button>
              <Button type="submit" disabled={busy}>Crear ficha</Button>
            </div>
          </form>}
      </Dialog>}

      {professionals.length === 0
        ? <p className="admin-empty">{isAdmin ? 'Primero creá una ficha profesional con «Nueva ficha».'
          : 'Todavía no tenés una ficha profesional vinculada. Consultá al administrador.'}</p>
        : <>
          {isAdmin && professionals.length > 1 && <FilterChips label="Profesional" value={selectedId}
            options={professionals.map((item) => ({ value: item.id, label: item.name }))}
            onChange={(id) => { if (!busy) { setSelectedId(id); setEditingGeneralSlot(undefined); } }} />}

          <div className="professional-head">
            {isAdmin && <h2>{selected?.name}</h2>}
            <p className="admin-muted">
              {agenda?.definition?.weeklySlots?.length > 0
                ? <>Horario del centro: {centerSummary(agenda.definition.weeklySlots)}.</>
                : 'El centro aún no tiene franjas habituales configuradas.'}
              {isAdmin && <> <Link to="/admin/agenda">Configurar agenda del centro</Link></>}
            </p>
          </div>

          <TabList label={'Configuración de ' + selected?.name} idPrefix="professional" value={tab} onChange={setTab}
            tabs={isAdmin ? [
              { value: 'services', label: 'Servicios', count: activeOfferings.length },
              { value: 'hours', label: 'Horario habitual', count: selected?.weeklySlots.length ?? 0 },
            ] : [
              { value: 'hours', label: 'Mi horario', count: selected?.weeklySlots.length ?? 0 },
              { value: 'services', label: 'Mis servicios', count: activeOfferings.length },
            ]} />

          <div role="tabpanel" id="professional-panel-services" aria-labelledby="professional-tab-services"
            hidden={tab !== 'services'} className="professional-tab">
            {isAdmin && <form className="professional-assign" onSubmit={assign}
              aria-label={'Sumar un servicio a ' + selected?.name}>
              <label className="admin-field">Servicio publicado
                <select name="serviceId" defaultValue="" required
                  disabled={busy || availableServices.length === 0}>
                  <option value="" disabled>
                    {availableServices.length === 0 ? 'Ya tiene todos los servicios publicados' : 'Elegí un servicio'}
                  </option>
                  {availableServices.map((service) => <option key={service.id} value={service.id}>
                    {service.name} ({service.durationMinutes} min)
                  </option>)}
                </select>
              </label>
              <Button type="submit" disabled={busy || availableServices.length === 0}>
                Asignar servicio
              </Button>
              <p className="professional-hint">
                Se reserva «{availabilityModeName(defaultAvailabilityMode(selected)).toLowerCase()}»
                {defaultAvailabilityMode(selected) === 'GENERAL' ? ', porque tiene horario habitual' : ''}.
                Después lo podés cambiar en la tarjeta del servicio.
              </p>
            </form>}

            <div className="professional-offerings" aria-label={'Servicios de ' + selected?.name}>
              {activeOfferings.length === 0
                ? <p className="admin-empty">{isAdmin ? 'Todavía no hay servicios asignados.'
                  : 'El administrador aún no te asignó servicios.'}</p>
                : activeOfferings.map((offering) => <ProfessionalOfferingCard key={offering.id}
                  professionalId={selected.id} offering={offering} busy={busy}
                  perform={perform} changeMode={changeMode}
                  removeService={isAdmin ? removeService : undefined} />)}
            </div>
          </div>

          <div role="tabpanel" id="professional-panel-hours" aria-labelledby="professional-tab-hours"
            hidden={tab !== 'hours'} className="professional-tab">
            <div className="professional-hours-head">
              <div>
                <h3>{isAdmin ? `Horario habitual de ${selected?.name}` : 'Tu horario habitual'}</h3>
                <p className="admin-muted">{isAdmin ? 'Se usa en sus servicios marcados «En su horario de siempre».'
                  : 'Se usa en tus servicios marcados «En su horario de siempre».'}</p>
              </div>
              <Button onClick={() => { setError(''); setEditingGeneralSlot(null); }} disabled={busy}>Agregar franja</Button>
            </div>
            {selected?.weeklySlots.length > 0
              ? <ul className="professional-slot-list" aria-label="Horario habitual">
                {selected.weeklySlots.map((slot) => <li key={slot.id}
                  className={slot.enabled ? 'professional-slot' : 'professional-slot is-off'}>
                  <div className="professional-slot__when">
                    <strong>{days[slot.weekday - 1]} {slot.startTime.slice(0, 5)}–{slot.endTime.slice(0, 5)}</strong>
                    <small>Desde {formatSlotDate(slot.effectiveFrom)}
                      {slot.effectiveUntil ? ' hasta ' + formatSlotDate(slot.effectiveUntil) : ''}</small>
                  </div>
                  <StatusBadge tone={slot.enabled ? 'success' : 'neutral'}>
                    {slot.enabled ? 'Activa' : 'Inactiva'}
                  </StatusBadge>
                  <div className="professional-slot-actions">
                    <Button variant="secondary" disabled={busy} onClick={() => { setError(''); setEditingGeneralSlot(slot); }}
                      aria-label={`Editar ${days[slot.weekday - 1]} ${slot.startTime.slice(0, 5)}`}>Editar</Button>
                    <Button variant="ghost" disabled={busy} onClick={() => toggleGeneralSlot(slot)}>
                      {slot.enabled ? 'Desactivar' : 'Reactivar'}
                    </Button>
                    <Button variant="ghost" disabled={busy} onClick={() => deleteGeneralSlot(slot)}>Borrar</Button>
                  </div>
                </li>)}
              </ul>
              : <p className="admin-empty">Sin horario habitual: sus servicios se reservan cuando abre el centro o en
                sus franjas especiales.</p>}
          </div>

          {editingGeneralSlot !== undefined && <Dialog
            title={editingGeneralSlot ? 'Editar franja habitual' : 'Agregar franja habitual'}
            description={selected?.name} busy={busy} onClose={() => setEditingGeneralSlot(undefined)}>
            <form className="professional-slot-form" onSubmit={addGeneralHours}
              aria-label={editingGeneralSlot ? 'Editar franja habitual' : 'Agregar franja habitual'}>
              <label className="admin-field">Día
                <select name="weekday" defaultValue={editingGeneralSlot?.weekday || 1} disabled={busy} data-autofocus>
                  {days.map((day, index) => <option key={day} value={index + 1}>{day}</option>)}
                </select>
              </label>
              <div className="professional-slot-form__pair">
                <label className="admin-field">Hora de inicio<input name="startTime" type="time" required disabled={busy}
                  defaultValue={editingGeneralSlot?.startTime?.slice(0, 5) || ''} /></label>
                <label className="admin-field">Hora de fin<input name="endTime" type="time" required disabled={busy}
                  defaultValue={editingGeneralSlot?.endTime?.slice(0, 5) || ''} /></label>
              </div>
              <div className="professional-slot-form__pair">
                <label className="admin-field">Vigente desde<input name="effectiveFrom" type="date" required disabled={busy}
                  defaultValue={editingGeneralSlot?.effectiveFrom || currentDefaultDate} /></label>
                <label className="admin-field">Vigente hasta<input name="effectiveUntil" type="date" disabled={busy}
                  defaultValue={editingGeneralSlot?.effectiveUntil || ''} aria-describedby="slot-until-hint" />
                  <small id="slot-until-hint">Vacío: sin vencimiento.</small>
                </label>
              </div>
              {modalError}
              <div className="admin-dialog__footer admin-dialog__footer--split">
                <Button variant="secondary" data-dialog-dismiss disabled={busy}>Cancelar</Button>
                <Button type="submit" disabled={busy}>
                  {editingGeneralSlot ? 'Guardar horario habitual' : 'Agregar horario habitual'}
                </Button>
              </div>
            </form>
          </Dialog>}
        </>}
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
