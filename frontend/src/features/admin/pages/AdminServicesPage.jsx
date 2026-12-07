import { useCallback, useEffect, useState } from 'react';
import { Link, Navigate } from 'react-router-dom';
import { useAuth } from '../../../auth/AuthContext.jsx';
import {
  createService,
  listServices,
  updateService,
  publishService,
  deactivateService,
} from '../../../api/servicesApi.js';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import Button from '../../../components/ui/Button.jsx';
import Dialog from '../components/Dialog.jsx';
import FilterChips from '../components/FilterChips.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import StatusBadge from '../components/StatusBadge.jsx';
import InfoTip from '../../../components/ui/InfoTip.jsx';
import '../../../styles/admin-services.css';
import Toast from '../components/Toast.jsx';
import ServiceStaffDialog from '../components/ServiceStaffDialog.jsx';
import ServicePhotosDialog from '../components/ServicePhotosDialog.jsx';
import RichTextEditor from '../components/RichTextEditor.jsx';
import { apiAssetUrl } from '../../../api/httpClient.js';
import { listProfessionals } from '../../../api/professionalsApi.js';
import { professionalsFor } from '../professionalAvailability.js';

const money = new Intl.NumberFormat('es-UY', { style: 'currency', currency: 'UYU' });
const statusLabels = { DRAFT: 'Borrador', PUBLISHED: 'Publicado', INACTIVE: 'Inactivo' };

const STATUS_FILTERS = [
  ['ALL', 'Todos'],
  ['PUBLISHED', 'Publicados'],
  ['DRAFT', 'Borradores'],
  ['INACTIVE', 'Inactivos'],
];

const statusTones = { DRAFT: 'warning', PUBLISHED: 'success', INACTIVE: 'neutral' };

const DEPOSIT_SHORTCUTS = [[0, 'Sin seña'], [0.25, '25 %'], [0.5, '50 %']];

/** Seña sugerida: porcentaje del precio, redondeado a pesos enteros. */
const depositFor = (price, share) => String(Math.round(Number(price) * share));

function NumberField({ name, label, value, onChange, error, hint, children, ...attributes }) {
  const hintId = hint ? `hint-${name}` : undefined;
  return <div className="service-field">
    <label htmlFor={`service-${name}`}>{label}</label>
    <input id={`service-${name}`} name={name} type="number" required inputMode="decimal" {...attributes}
      value={value} onChange={(event) => onChange(event.target.value)}
      aria-invalid={Boolean(error)}
      aria-describedby={[error ? `error-${name}` : null, hintId].filter(Boolean).join(' ') || undefined} />
    {children}
    {hint && <small id={hintId} className="service-hint">{hint}</small>}
    {error && <span id={`error-${name}`} className="service-error">{error}</span>}
  </div>;
}

/**
 * Formulario en tres bloques (qué es, tiempo y precio) y lo que se usa poco plegado en
 * "Más opciones". Precio, seña y tiempos son controlados para mostrar el cálculo en vivo.
 */
function ServiceForm({ service, defaults, onSave, onCancel, saving, error, fieldErrors }) {
  const values = service ?? defaults;
  const title = service ? 'Editar servicio' : 'Nuevo servicio';
  // Basta con saber si el usuario tocó algún campo para pedir confirmación al cerrar.
  const [dirty, setDirty] = useState(false);
  const [duration, setDuration] = useState(String(values?.durationMinutes ?? ''));
  const [waiting, setWaiting] = useState(String(values?.waitingMinutes ?? 0));
  const [price, setPrice] = useState(String(values?.currentPrice ?? ''));
  const [deposit, setDeposit] = useState(String(values?.currentDeposit ?? ''));

  const priceNumber = Number(price);
  const depositNumber = Number(deposit);
  const hasPrice = price !== '' && Number.isFinite(priceNumber);
  const hasDeposit = deposit !== '' && Number.isFinite(depositNumber);
  const depositTooHigh = hasPrice && hasDeposit && depositNumber > priceNumber;
  const depositError = fieldErrors.currentDeposit || (depositTooHigh ? 'La seña no puede superar el precio' : '');
  const occupied = Number(duration) > 0 ? Number(duration) + (Number(waiting) || 0) : 0;
  const moreOpen = Boolean(values?.conditions || values?.specialDay);

  function submit(event) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    // Los decimales viajan como texto para conservar su precisión hasta BigDecimal.
    onSave({
      name: data.get('name').trim(),
      durationMinutes: Number(duration),
      currentPrice: price,
      currentDeposit: deposit,
      description: data.get('description'),
      conditions: data.get('conditions'),
      waitingMinutes: Number(waiting),
      specialDay: data.get('specialDay') === 'on',
    });
  }

  function chooseShare(share) {
    setDeposit(share === 0 ? '0' : depositFor(price, share));
    setDirty(true);
  }

  return (
    <Dialog title={title} onClose={onCancel} busy={saving} size="lg" variant="fullscreen" dirty={dirty}
      description="Los cambios se aplican al catálogo y no modifican las reservas existentes.">
      <form className="service-form" onSubmit={submit} aria-label={title} onChange={() => setDirty(true)}>
        <fieldset disabled={saving}>
          <legend>Qué es</legend>
          <div className="service-field service-field--wide">
            <label htmlFor="service-name">Nombre</label>
            <input id="service-name" name="name" type="text" required maxLength={150} data-autofocus
              defaultValue={values?.name ?? ''} aria-invalid={Boolean(fieldErrors.name)}
              aria-describedby={fieldErrors.name ? 'error-name' : undefined} />
            {fieldErrors.name && <span id="error-name" className="service-error">{fieldErrors.name}</span>}
          </div>
          <div className="service-field service-field--wide">
            <label htmlFor="service-description">Descripción</label>
            <RichTextEditor id="service-description" name="description" maxLength={4000}
              defaultValue={values?.description || ''} invalid={Boolean(fieldErrors.description)}
              describedBy={[fieldErrors.description ? 'error-description' : null, 'hint-description']
                .filter(Boolean).join(' ')}
              toolbarLabel="Formato de la descripción" onEdit={() => setDirty(true)} />
            <small id="hint-description" className="service-hint">
              Seleccioná el texto y tocá un botón para resaltarlo o armar una lista.
            </small>
            {fieldErrors.description && <span id="error-description" className="service-error">
              {fieldErrors.description}
            </span>}
          </div>
        </fieldset>

        <fieldset disabled={saving}>
          <legend>Tiempo</legend>
          <NumberField name="durationMinutes" label="Duración (minutos)" min={1} max={2147483647} step={1}
            inputMode="numeric" value={duration} onChange={setDuration} error={fieldErrors.durationMinutes} />
          <NumberField name="waitingMinutes" label="Espera posterior (minutos)" min={0} max={1440} step={1}
            inputMode="numeric" value={waiting} onChange={setWaiting} error={fieldErrors.waitingMinutes}
            hint="Para limpiar o preparar la sala antes del próximo turno." />
          {occupied > 0 && <p className="service-summary service-field--wide">
            Ocupa <strong>{occupied} min</strong> en la agenda.
          </p>}
        </fieldset>

        <fieldset disabled={saving}>
          <legend>Precio</legend>
          <NumberField name="currentPrice" label="Precio ($ UYU)" min={0} max="9999999999.99" step="0.01"
            value={price} onChange={setPrice} error={fieldErrors.currentPrice} />
          <NumberField name="currentDeposit" label="Seña ($ UYU)" min={0} max="9999999999.99" step="0.01"
            value={deposit} onChange={setDeposit} error={depositError}>
            <div className="deposit-shortcuts" role="group" aria-label="Seña rápida">
              {DEPOSIT_SHORTCUTS.map(([share, label]) => {
                const target = share === 0 ? '0' : depositFor(price, share);
                return <button key={label} type="button" className="deposit-shortcut"
                  aria-pressed={hasDeposit && hasPrice && depositNumber === Number(target)}
                  disabled={share > 0 && !(priceNumber > 0)} onClick={() => chooseShare(share)}>
                  {label}
                </button>;
              })}
            </div>
          </NumberField>
          {hasPrice && hasDeposit && !depositTooHigh && <p className="service-summary service-field--wide"
            aria-live="polite">
            {depositNumber === 0
              ? <>Sin seña: se paga <strong>{money.format(priceNumber)}</strong> en el local.</>
              : <>Seña de <strong>{money.format(depositNumber)}</strong> para reservar. Resta{' '}
                <strong>{money.format(priceNumber - depositNumber)}</strong> en el local.</>}
          </p>}
        </fieldset>

        <details className="service-more" open={moreOpen}>
          <summary>Más opciones</summary>
          <fieldset disabled={saving}>
            <legend className="sr-only">Más opciones</legend>
            <div className="service-field service-field--wide">
              <label htmlFor="service-conditions">Condiciones vigentes</label>
              <textarea id="service-conditions" name="conditions" maxLength={4000} rows={3}
                defaultValue={values?.conditions || ''} aria-invalid={Boolean(fieldErrors.conditions)} />
              {fieldErrors.conditions && <span className="service-error">{fieldErrors.conditions}</span>}
            </div>
            <div className="service-flag">
              <label htmlFor="service-specialDay">
                <input id="service-specialDay" name="specialDay" type="checkbox" defaultChecked={Boolean(values?.specialDay)} />
                Servicio de Jornada Especial
              </label>
              <InfoTip label="Qué es un servicio de Jornada Especial">
                Solo se reserva dentro de una jornada especial de Horarios del centro, en bloques de su duración más la espera.
              </InfoTip>
            </div>
          </fieldset>
        </details>
        <p className="service-payments-note">
          Los medios de pago (efectivo, transferencia, Mercado Pago) se eligen en{' '}
          <Link to="/admin/pagos">Pagos</Link>.
        </p>
        {error && (
          <p className="service-error admin-alert" role="alert">
            {error}
          </p>
        )}
        <div className="admin-dialog__footer admin-dialog__footer--split">
          <Button variant="secondary" data-dialog-dismiss disabled={saving}>
            Cancelar
          </Button>
          <Button type="submit" disabled={saving || depositTooHigh}>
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

/** En la tarjeta: quién hace el servicio, o qué falta para que se pueda reservar. */
function ServiceStaffLine({ service, professionals, disabled, onAssign }) {
  if (!professionals || service.status === 'INACTIVE') return null;
  const staff = professionalsFor(professionals, service.id);
  if (staff.length > 0) {
    return <p className="service-staff">
      <Icon name="person" size={16} />
      <span>Lo {staff.length === 1 ? 'hace' : 'hacen'}: {staff.map((item) => item.name).join(', ')}</span>
      <button type="button" className="service-staff__more" disabled={disabled} onClick={onAssign}
        aria-label={`Sumar profesionales a ${service.name}`}>Sumar</button>
    </p>;
  }
  return <div className="service-staff service-staff--missing">
    <span><strong>Nadie lo hace todavía.</strong> Las clientas no lo pueden reservar.</span>
    <Button variant="secondary" disabled={disabled} onClick={onAssign}
      aria-label={`Elegir quién hace ${service.name}`}>Elegir quién lo hace</Button>
  </div>;
}

function ServicesContent({ isAdmin }) {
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
  // Quién hace cada servicio. null: no se sabe (colaborador o no se pudo cargar) y no se muestra.
  const [professionals, setProfessionals] = useState(null);
  const [staffing, setStaffing] = useState(null);
  const [photosFor, setPhotosFor] = useState(null);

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
      // Publicado pero sin nadie que lo haga, todavía no se puede reservar: se ofrece elegir quién.
      if (confirmation.action === 'publish' && professionals
        && professionalsFor(professionals, result.id).length === 0) setStaffing({ service: result });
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

  // Solo administración asigna profesionales; si la lista falla, la pantalla sigue sin esa información.
  const loadProfessionals = useCallback((signal) => (isAdmin
    ? listProfessionals(signal).then((data) => { if (!signal?.aborted) setProfessionals(data); }, () => {})
    : Promise.resolve()), [isAdmin]);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setLoadError(null);
    loadProfessionals(controller.signal);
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
  }, [attempt, loadProfessionals]);

  function openForm(service, copyFrom = null) {
    setEditing(service);
    setTemplate(copyFrom ? { ...copyFrom, name: `${copyFrom.name} (copia)` } : null);
    setSaveError('');
    setFieldErrors({});
    setNotice('');
  }

  async function save(data) {
    if (saving) return;
    // El formulario ya lo avisa en vivo; esto cubre un envío con Enter antes de que se vea.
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
      // Un servicio nuevo todavía no se puede reservar: se ofrece el último paso enseguida.
      if (!editing && professionals) setStaffing({ service: result, fresh: true });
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

  function photosChanged(serviceId, images) {
    setServices((current) => current.map((item) => (item.id === serviceId ? { ...item, images } : item)));
  }

  function replaceService(result) {
    setServices((current) => current.map((item) => (item.id === result.id ? result : item)));
  }

  async function staffChanged(result, message) {
    replaceService(result);
    await loadProfessionals();
    if (message) setNotice(message);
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
            {loadError.status === 403
              ? 'No tenés permisos para administrar servicios.'
              : 'No se pudieron cargar los servicios.'}
          </p>
          <Button variant="secondary" onClick={() => setAttempt((value) => value + 1)}>
            Reintentar
          </Button>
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
                  {service.images?.[0] && <img className="service-card__cover" src={apiAssetUrl(service.images[0].url)}
                    alt="" loading="lazy" />}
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
                    <ServiceStaffLine service={service} professionals={professionals}
                      disabled={saving} onAssign={() => setStaffing({ service })} />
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
                      variant="secondary"
                      onClick={() => setPhotosFor(service.id)}
                      disabled={saving}
                      aria-label={`Fotos de ${service.name}`}
                    >
                      <Icon name="image" size={18} />
                      Fotos{service.images?.length ? ` (${service.images.length})` : ''}
                    </Button>
                    <Button
                      variant="ghost"
                      onClick={() => openForm(null, service)}
                      disabled={saving}
                      aria-label={`Duplicar ${service.name}`}
                    >
                      Duplicar
                    </Button>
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
          {staffing && professionals && (
            <ServiceStaffDialog
              key={staffing.service.id}
              service={services.find((item) => item.id === staffing.service.id) ?? staffing.service}
              professionals={professionals}
              fresh={staffing.fresh}
              onChanged={staffChanged}
              onClose={() => setStaffing(null)}
            />
          )}
          {photosFor && (
            <ServicePhotosDialog
              service={services.find((item) => item.id === photosFor)}
              onChanged={photosChanged}
              onClose={() => setPhotosFor(null)}
            />
          )}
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
  return <ServicesContent isAdmin={role === 'ADMIN'} />;
}
