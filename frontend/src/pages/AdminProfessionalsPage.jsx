import { useCallback, useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';
import { listServices } from '../api/servicesApi.js';
import {
  addProfessionalWeeklySlot,
  assignProfessionalService,
  createProfessional,
  listEligibleStaff,
  listProfessionals,
} from '../api/professionalsApi.js';
import PageHeading from '../components/ui/PageHeading.jsx';
import Button from '../components/ui/Button.jsx';
import '../styles/admin-professionals.css';

const days = ['Lunes', 'Martes', 'Miércoles', 'Jueves', 'Viernes', 'Sábado', 'Domingo'];

function ProfessionalConfiguration() {
  const { endSession } = useAuth();
  const [professionals, setProfessionals] = useState([]);
  const [eligibleStaff, setEligibleStaff] = useState([]);
  const [services, setServices] = useState([]);
  const [selectedId, setSelectedId] = useState('');
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [denied, setDenied] = useState(false);

  const load = useCallback(async () => {
    const [nextProfessionals, nextStaff, nextServices] = await Promise.all([
      listProfessionals(), listEligibleStaff(), listServices(),
    ]);
    setProfessionals(nextProfessionals);
    setEligibleStaff(nextStaff);
    setServices(nextServices);
    setSelectedId((current) => nextProfessionals.some((item) => item.id === current)
      ? current : (nextProfessionals[0]?.id || ''));
  }, []);

  useEffect(() => {
    let active = true;
    load().catch((failure) => {
      if (!active) return;
      if (failure.status === 401) endSession();
      if (failure.status === 403) setDenied(true);
      setError(failure.message || 'No pudimos cargar los profesionales.');
    }).finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [load, endSession]);

  async function submit(action, success) {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const result = await action();
      await load();
      setNotice(success);
      return { saved: true, result };
    } catch (failure) {
      if (failure.status === 401) endSession();
      if (failure.status === 403) setDenied(true);
      setError(failure.message || 'No pudimos guardar los cambios.');
      return { saved: false };
    } finally {
      setBusy(false);
    }
  }

  const selected = professionals.find((item) => item.id === selectedId);
  const availableServices = services.filter((service) => service.status === 'PUBLISHED'
    && !selected?.services.some((offering) => offering.serviceId === service.id && offering.enabled));

  function register(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    submit(() => createProfessional({ userId: data.get('userId'), name: data.get('name').trim() }),
      'Ficha profesional creada. Ahora asigná un servicio y un horario.')
      .then(({ saved, result }) => {
        if (saved) {
          setSelectedId(result.id);
          form.reset();
        }
      });
  }

  function assign(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const serviceId = new FormData(form).get('serviceId');
    submit(() => assignProfessionalService(selectedId, serviceId),
      'Servicio asignado al profesional.')
      .then(({ saved }) => { if (saved) form.reset(); });
  }

  function addHours(event) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    submit(() => addProfessionalWeeklySlot(selectedId, {
      weekday: Number(data.get('weekday')),
      startTime: data.get('startTime'),
      endTime: data.get('endTime'),
      effectiveFrom: data.get('effectiveFrom'),
      effectiveUntil: data.get('effectiveUntil') || null,
    }), 'Horario habitual agregado.')
      .then(({ saved }) => { if (saved) form.reset(); });
  }

  if (denied) return <p role="alert">No tenés permisos para configurar profesionales.</p>;
  return (
    <section className="container page-section professional-config">
      <PageHeading title="Profesionales y servicios"
        description="Asigná servicios publicados y horarios habituales a cada profesional." />
      <p>La agenda del centro también debe estar configurada. Un horario del profesional no abre por sí solo un turno.</p>
      {loading && <p role="status">Cargando configuración…</p>}
      {error && <p className="professional-error" role="alert">{error}</p>}
      {notice && <p role="status">{notice}</p>}
      {!loading && <>
        <form className="professional-panel" onSubmit={register}>
          <h2>1. Crear ficha profesional</h2>
          {eligibleStaff.length === 0 ? <p>No hay cuentas Admin o Colaborador disponibles para vincular.</p> : <>
            <label>Cuenta
              <select name="userId" required defaultValue="" disabled={busy}>
                <option value="" disabled>Elegí una cuenta</option>
                {eligibleStaff.map((account) => <option key={account.userId} value={account.userId}>
                  {account.email || account.phone} ({account.role === 'ADMIN' ? 'Admin' : 'Colaborador'})
                </option>)}
              </select>
            </label>
            <label>Nombre visible del profesional
              <input name="name" type="text" maxLength="150" required disabled={busy} />
            </label>
            <Button type="submit" disabled={busy}>Crear ficha</Button>
          </>}
        </form>

        <div className="professional-panel">
          <h2>2. Configurar servicios y horario</h2>
          {professionals.length === 0 ? <p>Primero creá una ficha profesional.</p> : <>
            <label>Profesional
              <select value={selectedId} onChange={(event) => setSelectedId(event.target.value)} disabled={busy}>
                {professionals.map((item) => <option key={item.id} value={item.id}>{item.name}</option>)}
              </select>
            </label>
            <p>Los servicios con horario habitual se pueden reservar únicamente cuando coinciden con la agenda del centro.</p>
            <form className="professional-inline-form" onSubmit={assign}>
              <label>Servicio publicado
                <select name="serviceId" defaultValue="" required disabled={busy || availableServices.length === 0}>
                  <option value="" disabled>Elegí un servicio</option>
                  {availableServices.map((service) => <option key={service.id} value={service.id}>
                    {service.name} ({service.durationMinutes} min)
                  </option>)}
                </select>
              </label>
              <Button type="submit" disabled={busy || availableServices.length === 0}>Asignar servicio</Button>
            </form>
            {selected?.services.length > 0 && <ul aria-label="Servicios asignados">
              {selected.services.map((offering) => <li key={offering.id}>
                {offering.serviceName}{offering.enabled ? '' : ' (deshabilitado)'}
              </li>)}
            </ul>}
            <form className="professional-inline-form" onSubmit={addHours}>
              <h3>Agregar franja semanal</h3>
              <div className="professional-fields">
                <label>Día
                  <select name="weekday" defaultValue="1" disabled={busy}>
                    {days.map((day, index) => <option key={day} value={index + 1}>{day}</option>)}
                  </select>
                </label>
                <label>Desde<input name="startTime" type="time" required disabled={busy} /></label>
                <label>Hasta<input name="endTime" type="time" required disabled={busy} /></label>
                <label>Vigente desde<input name="effectiveFrom" type="date" required disabled={busy} /></label>
                <label>Vigente hasta (opcional)<input name="effectiveUntil" type="date" disabled={busy} /></label>
              </div>
              <Button type="submit" disabled={busy}>Agregar horario</Button>
            </form>
            {selected?.weeklySlots.length > 0 && <ul aria-label="Horario habitual">
              {selected.weeklySlots.map((slot) => <li key={slot.id}>
                {days[slot.weekday - 1]} {slot.startTime.slice(0, 5)}–{slot.endTime.slice(0, 5)}
                {' · desde '}{slot.effectiveFrom}{slot.effectiveUntil ? ` hasta ${slot.effectiveUntil}` : ''}
              </li>)}
            </ul>}
          </>}
        </div>
      </>}
    </section>
  );
}

export default function AdminProfessionalsPage() {
  const { isAuthenticated, role } = useAuth();
  if (!isAuthenticated) return <Navigate to="/ingresar" replace />;
  if (role !== 'ADMIN') return <section className="container page-section">
    <PageHeading title="Acceso restringido" description="Solo administradores pueden configurar profesionales." />
    <Button to="/mi-cuenta">Volver a mi cuenta</Button>
  </section>;
  return <ProfessionalConfiguration />;
}
