import { useEffect, useRef, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';
import {
  createService,
  listServices,
  updateService,
  publishService,
  deactivateService,
} from '../api/servicesApi.js';
import PageHeading from '../components/ui/PageHeading.jsx';
import Button from '../components/ui/Button.jsx';
import '../styles/admin-services.css';

const money = new Intl.NumberFormat('es-UY', { style: 'currency', currency: 'UYU' });
const statusLabels = { DRAFT: 'Borrador', PUBLISHED: 'Publicado', INACTIVE: 'Inactivo' };

function ServiceForm({ service, onSave, onCancel, saving, error, fieldErrors }) {
  const nameInput = useRef(null);
  useEffect(() => {
    nameInput.current?.focus();
  }, []);

  function submit(event) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    // Los decimales viajan como texto para conservar su precisión hasta BigDecimal.
    onSave({
      name: data.get('name').trim(),
      durationMinutes: Number(data.get('durationMinutes')),
      currentPrice: data.get('currentPrice'),
      currentDeposit: data.get('currentDeposit'),
      description: data.get('description'),
      conditions: data.get('conditions'),
      waitingMinutes: Number(data.get('waitingMinutes')),
    });
  }

  return (
    <form
      className="service-form"
      onSubmit={submit}
      aria-label={service ? 'Editar servicio' : 'Nuevo servicio'}
    >
      <h2>{service ? 'Editar servicio' : 'Nuevo servicio'}</h2>
      <p>Los cambios se aplican al catálogo y no modifican las reservas existentes.</p>
      <fieldset disabled={saving}>
        <legend className="service-sr-only">Datos del servicio</legend>
        {[
          ['name', 'Nombre', 'text', { maxLength: 150 }],
          ['waitingMinutes', 'Espera posterior (minutos)', 'number', { min: 0, max: 1440, step: 1 }],
          ['durationMinutes', 'Duración (minutos)', 'number', { min: 1, max: 2147483647, step: 1 }],
          [
            'currentPrice',
            'Precio ($ UYU)',
            'number',
            { min: 0, max: '9999999999.99', step: '0.01' },
          ],
          [
            'currentDeposit',
            'Seña ($ UYU)',
            'number',
            { min: 0, max: '9999999999.99', step: '0.01' },
          ],
        ].map(([name, label, type, attributes]) => (
          <div className="service-field" key={name}>
            <label htmlFor={`service-${name}`}>{label}</label>
            <input
              id={`service-${name}`}
              name={name}
              type={type}
              required
              {...attributes}
              ref={name === 'name' ? nameInput : undefined}
              defaultValue={service?.[name] ?? (name === 'waitingMinutes' ? 0 : '')}
              aria-invalid={Boolean(fieldErrors[name])}
              aria-describedby={fieldErrors[name] ? `error-${name}` : undefined}
            />
            {fieldErrors[name] && (
              <span id={`error-${name}`} className="service-error">
                {fieldErrors[name]}
              </span>
            )}
          </div>
        ))}
        {['description', 'conditions'].map((name) => <div className="service-field" key={name}>
          <label htmlFor={'service-' + name}>{name === 'description' ? 'Descripción' : 'Condiciones vigentes'}</label>
          <textarea id={'service-' + name} name={name} maxLength={4000} rows={4}
            defaultValue={service?.[name] || ''} aria-invalid={Boolean(fieldErrors[name])} />
          {fieldErrors[name] && <span className="service-error">{fieldErrors[name]}</span>}
        </div>)}
      </fieldset>
      {error && (
        <p className="service-error" role="alert">
          {error}
        </p>
      )}
      <div className="service-actions">
        <Button type="submit" disabled={saving}>
          {saving ? 'Guardando…' : 'Guardar servicio'}
        </Button>
        <Button variant="secondary" onClick={onCancel} disabled={saving}>
          Cancelar
        </Button>
      </div>
    </form>
  );
}

function ServicesContent() {
  const { endSession } = useAuth();
  const [services, setServices] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);
  const [attempt, setAttempt] = useState(0);
  const [editing, setEditing] = useState(undefined);
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [notice, setNotice] = useState('');
  const [confirmation, setConfirmation] = useState(null);
  const [actionError, setActionError] = useState('');

  function requestStatusChange(service, action) {
    setNotice('');
    setActionError('');
    setConfirmation({ service, action });
  }

  async function confirmStatusChange() {
    if (saving) return;
    setSaving(true);
    setActionError('');
    try {
      const result =
        confirmation.action === 'publish'
          ? await publishService(confirmation.service.id)
          : await deactivateService(confirmation.service.id);
      setServices((current) => current.map((item) => (item.id === result.id ? result : item)));
      setNotice(
        confirmation.action === 'publish'
          ? 'Servicio publicado correctamente.'
          : 'Servicio desactivado correctamente.'
      );
      setConfirmation(null);
    } catch (error) {
      if ([401, 403].includes(error.status)) {
        setLoadError(error);
        setConfirmation(null);
      } else {
        setActionError(error.message || 'No se pudo completar la operación.');
      }
    } finally {
      setSaving(false);
    }
  }

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setLoadError(null);
    listServices(controller.signal)
      .then((data) => {
        if (!controller.signal.aborted) setServices(data);
      })
      .catch((error) => {
        if (!controller.signal.aborted) setLoadError(error);
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [attempt]);

  function openForm(service) {
    setEditing(service);
    setSaveError('');
    setFieldErrors({});
    setNotice('');
  }

  async function save(data) {
    if (saving) return;
    if (Number(data.currentDeposit) > Number(data.currentPrice)) {
      setFieldErrors({ currentDeposit: 'La seña no puede superar el precio' });
      return;
    }
    if (!data.name) {
      setFieldErrors({ name: 'El nombre es obligatorio' });
      return;
    }
    setSaving(true);
    setSaveError('');
    setFieldErrors({});
    try {
      const result = editing ? await updateService(editing.id, data) : await createService(data);
      setServices((current) =>
        [...current.filter((item) => item.id !== result.id), result].sort((a, b) =>
          a.name.localeCompare(b.name)
        )
      );
      setNotice(editing ? 'Servicio actualizado correctamente.' : 'Servicio creado correctamente.');
      setEditing(undefined);
    } catch (error) {
      if ([401, 403].includes(error.status)) {
        setLoadError(error);
        setEditing(undefined);
      } else {
        setSaveError(error.message || 'No se pudo guardar el servicio. Intentá nuevamente.');
        setFieldErrors(error.body?.errors || {});
      }
    } finally {
      setSaving(false);
    }
  }

  return (
    <section className="container page-section services-admin">
      <PageHeading
        title="Administrar servicios"
        description="Configurá los servicios, su duración y sus importes."
      />
      {loading && <p role="status">Cargando servicios…</p>}
      {loadError && (
        <div className="service-feedback" role="alert">
          <p>
            {loadError.status === 401
              ? 'Tu sesión no es válida. Volvé a ingresar.'
              : loadError.status === 403
                ? 'No tenés permisos para administrar servicios.'
                : 'No se pudieron cargar los servicios.'}
          </p>
          <Button variant="secondary" onClick={() => setAttempt((value) => value + 1)}>
            Reintentar
          </Button>
          {loadError.status === 401 && (
            <Button to="/ingresar" onClick={endSession}>
              Ir a ingresar
            </Button>
          )}
        </div>
      )}
      {!loading && !loadError && (
        <>
          <div className="service-toolbar">
            <p>
              {services.length} {services.length === 1 ? 'servicio' : 'servicios'}
            </p>
            <Button
              onClick={() => openForm(null)}
              disabled={saving || editing !== undefined || confirmation !== null}
            >
              Nuevo servicio
            </Button>
          </div>
          {notice && (
            <p className="service-feedback" role="status">
              {notice}
            </p>
          )}
          {confirmation && (
            <section className="service-form" aria-label="Confirmar cambio de estado">
              <h2>
                {confirmation.action === 'publish' ? 'Publicar servicio' : 'Desactivar servicio'}
              </h2>
              <p>
                <strong>{confirmation.service.name}</strong> ·{' '}
                {confirmation.service.durationMinutes} min · Precio:{' '}
                {money.format(confirmation.service.currentPrice)} · Seña:{' '}
                {money.format(confirmation.service.currentDeposit)}
              </p>
              <p>
                {confirmation.action === 'publish'
                  ? 'El servicio quedará disponible para nuevas operaciones, sujeto a la disponibilidad de los profesionales.'
                  : 'El servicio dejará de ofrecerse para nuevas reservas. Las reservas y operaciones existentes se conservarán.'}
              </p>
              {actionError && (
                <p role="alert" className="service-error">
                  {actionError}
                </p>
              )}
              <div className="service-actions">
                <Button onClick={confirmStatusChange} disabled={saving}>
                  {saving
                    ? 'Procesando…'
                    : confirmation.action === 'publish'
                      ? 'Confirmar publicación'
                      : 'Confirmar desactivación'}
                </Button>
                <Button variant="secondary" disabled={saving} onClick={() => setConfirmation(null)}>
                  Cancelar
                </Button>
              </div>
            </section>
          )}
          {editing !== undefined && (
            <ServiceForm
              key={editing?.id || 'new'}
              service={editing}
              onSave={save}
              onCancel={() => setEditing(undefined)}
              saving={saving}
              error={saveError}
              fieldErrors={fieldErrors}
            />
          )}
          {services.length === 0 ? (
            <p className="service-feedback">
              Todavía no hay servicios. Creá el primero para comenzar.
            </p>
          ) : (
            <ul className="service-list" aria-label="Servicios registrados">
              {services.map((service) => (
                <li key={service.id} className="service-card">
                  <div>
                    <h2>{service.name}</h2>
                    <span
                      className={`service-status service-status--${service.status?.toLowerCase()}`}
                    >
                      {statusLabels[service.status] || 'Estado no disponible'}
                    </span>
                    <dl>
                      <div>
                        <dt>Duración</dt>
                        <dd>{service.durationMinutes} min</dd>
                      </div>
                      <div>
                        <dt>Precio</dt>
                        <dd>{money.format(service.currentPrice)}</dd>
                      </div>
                      <div>
                        <dt>Seña</dt>
                        <dd>{money.format(service.currentDeposit)}</dd>
                      </div>
                    </dl>
                  </div>
                  <div className="service-actions">
                    <Button
                      variant="secondary"
                      onClick={() => openForm(service)}
                      disabled={saving || editing !== undefined || confirmation !== null}
                      aria-label={`Editar ${service.name}`}
                    >
                      Editar
                    </Button>
                    {service.status !== 'PUBLISHED' && (
                      <Button
                        variant="secondary"
                        disabled={saving || editing !== undefined || confirmation !== null}
                        aria-label={`Publicar ${service.name}`}
                        onClick={() => requestStatusChange(service, 'publish')}
                      >
                        Publicar
                      </Button>
                    )}
                    {service.status !== 'INACTIVE' && (
                      <Button
                        variant="secondary"
                        disabled={saving || editing !== undefined || confirmation !== null}
                        aria-label={`Desactivar ${service.name}`}
                        onClick={() => requestStatusChange(service, 'deactivate')}
                      >
                        Desactivar
                      </Button>
                    )}
                  </div>
                </li>
              ))}
            </ul>
          )}
        </>
      )}
    </section>
  );
}

export default function AdminServicesPage() {
  const { isAuthenticated, role, permissions = [] } = useAuth();
  // La protección visual complementa los permisos obligatorios del backend.
  if (!isAuthenticated) return <Navigate to="/ingresar" replace />;
  if (role !== 'ADMIN' && !(role === 'COLLABORATOR' && permissions.includes('MANAGE_SERVICES')))
    return (
      <section className="container page-section">
        <PageHeading
          title="Acceso restringido"
          description="Solo administradores pueden gestionar servicios."
        />
        <Button to="/mi-cuenta">Volver a mi cuenta</Button>
      </section>
    );
  return <ServicesContent />;
}
