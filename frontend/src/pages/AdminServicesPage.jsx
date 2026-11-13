import { useEffect, useState } from 'react';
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
import Dialog from '../components/admin/Dialog.jsx';
import FilterChips from '../components/admin/FilterChips.jsx';
import Icon from '../components/admin/Icon.jsx';
import StatusBadge from '../components/admin/StatusBadge.jsx';
import '../styles/admin-services.css';
import Toast from '../components/admin/Toast.jsx';
import PaymentConditionsDialog from '../components/admin/PaymentConditionsDialog.jsx';
import { percentageAmount } from '../utils/paymentAmounts.js';

const money = new Intl.NumberFormat('es-UY', { style: 'currency', currency: 'UYU' });
const statusLabels = { DRAFT: 'Borrador', PUBLISHED: 'Publicado', INACTIVE: 'Inactivo' };

const STATUS_FILTERS = [
  ['ALL', 'Todos'],
  ['PUBLISHED', 'Publicados'],
  ['DRAFT', 'Borradores'],
  ['INACTIVE', 'Inactivos'],
];

const statusTones = { DRAFT: 'warning', PUBLISHED: 'success', INACTIVE: 'neutral' };

function ServiceForm({ service, defaults, onSave, onCancel, saving, error, fieldErrors }) {
  const values = service ?? defaults;
  const title = service ? 'Editar servicio' : 'Nuevo servicio';
  // Los campos no son controlados: basta con saber si el usuario tocó alguno.
  const [dirty, setDirty] = useState(false);

  function submit(event) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    const configuredDeposit = service?.paymentMode === 'FULL_PAYMENT' ? data.get('currentPrice')
      : service?.depositType === 'PERCENTAGE'
        ? percentageAmount(data.get('currentPrice'), service.depositValue)
        : service?.currentDeposit;
    // Los decimales viajan como texto para conservar su precisión hasta BigDecimal.
    onSave({
      name: data.get('name').trim(),
      durationMinutes: Number(data.get('durationMinutes')),
      currentPrice: data.get('currentPrice'),
      currentDeposit: service ? configuredDeposit : data.get('currentDeposit'),
      description: data.get('description'),
      conditions: data.get('conditions'),
      waitingMinutes: Number(data.get('waitingMinutes')),
    });
  }

  return (
    <Dialog title={title} onClose={onCancel} busy={saving} size="lg" variant="fullscreen" dirty={dirty}
      description="Los cambios se aplican al catálogo y no modifican las reservas existentes.">
      <form className="service-form" onSubmit={submit} aria-label={title} onChange={() => setDirty(true)}>
        <fieldset disabled={saving}>
          <legend className="sr-only">Datos del servicio</legend>
          {[
            ['name', 'Nombre', 'text', { maxLength: 150 }],
            ['durationMinutes', 'Duración (minutos)', 'number', { min: 1, max: 2147483647, step: 1 }],
            ['waitingMinutes', 'Espera posterior (minutos)', 'number', { min: 0, max: 1440, step: 1 }],
            ['currentPrice', 'Precio ($ UYU)', 'number', { min: 0, max: '9999999999.99', step: '0.01' }],
            ['currentDeposit', 'Seña ($ UYU)', 'number', { min: 0, max: '9999999999.99', step: '0.01' }],
          ].filter(([name]) => !service || name !== 'currentDeposit').map(([name, label, type, attributes]) => (
            <div className="service-field" key={name}>
              <label htmlFor={`service-${name}`}>{label}</label>
              <input
                id={`service-${name}`}
                name={name}
                type={type}
                required
                {...attributes}
                data-autofocus={name === 'name' ? true : undefined}
                defaultValue={values?.[name] ?? (name === 'waitingMinutes' ? 0 : '')}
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
            <textarea id={'service-' + name} name={name} maxLength={4000} rows={3}
              defaultValue={values?.[name] || ''} aria-invalid={Boolean(fieldErrors[name])} />
            {fieldErrors[name] && <span className="service-error">{fieldErrors[name]}</span>}
          </div>)}
        </fieldset>
        {service && <p>La seña y los medios de pago se configuran en Condiciones de pago.</p>}
        {error && (
          <p className="service-error admin-alert" role="alert">
            {error}
          </p>
        )}
        <div className="admin-dialog__footer admin-dialog__footer--split">
          <Button variant="secondary" data-dialog-dismiss disabled={saving}>
            Cancelar
          </Button>
          <Button type="submit" disabled={saving}>
            {saving ? 'Guardando…' : 'Guardar servicio'}
          </Button>
        </div>
      </form>
    </Dialog>
  );
}

function StatusChangeDialog({ confirmation, saving, error, onConfirm, onClose }) {
  const { service, action } = confirmation;
  const publish = action === 'publish';
  return (
    <Dialog title={publish ? 'Publicar servicio' : 'Desactivar servicio'} onClose={onClose} busy={saving}
      mobileClose={false} description={service.name}
      footer={<>
        <Button variant="secondary" disabled={saving} onClick={onClose} data-autofocus>
          Cancelar
        </Button>
        <Button variant={publish ? 'primary' : 'danger'} onClick={onConfirm} disabled={saving}>
          {saving ? 'Procesando…' : publish ? 'Confirmar publicación' : 'Confirmar desactivación'}
        </Button>
      </>}>
      <dl className="admin-summary">
        <div><dt>Servicio</dt><dd>{service.name}</dd></div>
        <div><dt>Duración</dt><dd>{service.durationMinutes} min</dd></div>
        <div><dt>Precio</dt><dd>{money.format(service.currentPrice)}</dd></div>
        <div><dt>Seña</dt><dd>{money.format(service.currentDeposit)}</dd></div>
      </dl>
      <p className="admin-warning">
        {publish
          ? 'El servicio quedará disponible para nuevas operaciones, sujeto a la disponibilidad de los profesionales.'
          : 'El servicio dejará de ofrecerse para nuevas reservas. Las reservas y operaciones existentes se conservarán.'}
      </p>
      {error && (
        <p role="alert" className="service-error admin-alert">
          {error}
        </p>
      )}
    </Dialog>
  );
}

function ServicesContent() {
  const { endSession, role } = useAuth();
  const [paymentService, setPaymentService] = useState(null);
  const [services, setServices] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);
  const [attempt, setAttempt] = useState(0);
  // undefined: formulario cerrado; null: servicio nuevo; objeto: servicio en edición.
  const [editing, setEditing] = useState(undefined);
  const [template, setTemplate] = useState(null);
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [notice, setNotice] = useState('');
  const [confirmation, setConfirmation] = useState(null);
  const [actionError, setActionError] = useState('');
  const [filter, setFilter] = useState('ALL');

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

  function openForm(service, copyFrom = null) {
    setEditing(service);
    setTemplate(copyFrom ? { ...copyFrom, name: `${copyFrom.name} (copia)` } : null);
    setSaveError('');
    setFieldErrors({});
    setNotice('');
  }

  async function save(data) {
    if (saving) return;
    if (Number(data.currentDeposit) > Number(data.currentPrice)) {
      if (editing) setSaveError('La seña no puede superar el precio');
      else setFieldErrors({ currentDeposit: 'La seña no puede superar el precio' });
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

  const visible = filter === 'ALL' ? services : services.filter((item) => item.status === filter);
  const filterOptions = STATUS_FILTERS.map(([value, label]) => ({
    value,
    label,
    count: value === 'ALL' ? services.length : services.filter((item) => item.status === value).length,
  }));

  return (
    <section className="admin-page services-admin">
      <PageHeading
        title="Servicios"
        description="Configurá los servicios, su duración y sus importes."
      />
      {loading && <p role="status">Cargando servicios…</p>}
      {loadError && (
        <div className="service-feedback admin-alert" role="alert">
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
            {services.length > 0
              ? <FilterChips label="Filtrar por estado" options={filterOptions} value={filter} onChange={setFilter} />
              : <span />}
            <Button onClick={() => openForm(null)} disabled={saving}>
              <Icon name="plus" size={18} />
              Nuevo servicio
            </Button>
          </div>
          {services.length === 0 ? (
            <p className="service-feedback admin-empty">
              Todavía no hay servicios. Creá el primero para comenzar.
            </p>
          ) : visible.length === 0 ? (
            <p className="admin-empty">No hay servicios con este estado.</p>
          ) : (
            <ul className="service-list" aria-label="Servicios registrados">
              {visible.map((service) => (
                <li key={service.id} className="service-card">
                  <div>
                    <h2>{service.name}</h2>
                    <StatusBadge tone={statusTones[service.status] || 'neutral'}>
                      {statusLabels[service.status] || 'Estado no disponible'}
                    </StatusBadge>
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
                      disabled={saving}
                      aria-label={`Editar ${service.name}`}
                    >
                      Editar
                    </Button>
                    <Button
                      variant="ghost"
                      onClick={() => openForm(null, service)}
                      disabled={saving}
                      aria-label={`Duplicar ${service.name}`}
                    >
                      Duplicar
                    </Button>
                    {role === 'ADMIN' && service.status !== 'INACTIVE' && <Button variant="secondary"
                      onClick={() => setPaymentService(service)} aria-label={`Condiciones de pago de ${service.name}`}>
                      Condiciones de pago
                    </Button>}
                    {service.status !== 'PUBLISHED' && (
                      <Button
                        variant="secondary"
                        disabled={saving}
                        aria-label={`Publicar ${service.name}`}
                        onClick={() => requestStatusChange(service, 'publish')}
                      >
                        Publicar
                      </Button>
                    )}
                    {service.status !== 'INACTIVE' && (
                      <Button
                        variant="ghost"
                        disabled={saving}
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
          <Toast message={notice} onDismiss={() => setNotice('')} />
          {confirmation && (
            <StatusChangeDialog
              confirmation={confirmation}
              saving={saving}
              error={actionError}
              onConfirm={confirmStatusChange}
              onClose={() => setConfirmation(null)}
            />
          )}
          {paymentService && <PaymentConditionsDialog service={paymentService} onClose={() => {
            setPaymentService(null); setAttempt((value) => value + 1);
          }}
            onSaved={(result) => {
              setServices((items) => items.map((item) => item.id === result.serviceId
                ? { ...item, currentDeposit: result.requiredAmount, paymentConditionsConfigured: true,
                  paymentMode: result.paymentMode, depositType: result.depositType, depositValue: result.depositValue } : item));
              setPaymentService(null); setNotice('Condiciones de pago actualizadas correctamente.');
            }} />}
          {editing !== undefined && (
            <ServiceForm
              key={editing?.id || 'new'}
              service={editing}
              defaults={template}
              onSave={save}
              onCancel={() => setEditing(undefined)}
              saving={saving}
              error={saveError}
              fieldErrors={fieldErrors}
            />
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
      <section className="admin-page">
        <PageHeading
          title="Acceso restringido"
          description="Solo administradores pueden gestionar servicios."
        />
        <Button to="/mi-cuenta">Volver a mi cuenta</Button>
      </section>
    );
  return <ServicesContent />;
}
