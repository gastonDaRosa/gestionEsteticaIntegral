import { useEffect, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { useAuth } from '../../../auth/AuthContext.jsx';
import {
  listUsers,
  saveUser,
  setUserEnabled,
  inviteUser,
  requestEmailChange,
  findClients,
} from '../../../api/usersApi.js';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import Button from '../../../components/ui/Button.jsx';
import Dialog from '../components/Dialog.jsx';
import FilterChips from '../components/FilterChips.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import StatusBadge from '../components/StatusBadge.jsx';
import Toast from '../components/Toast.jsx';

const roles = { CUSTOMER: 'Cliente', ADMIN: 'Administrador', COLLABORATOR: 'Colaborador' };
const permissions = {
  MANAGE_SERVICES: 'Administrar servicios',
  MANAGE_AGENDA: 'Configurar disponibilidad',
};
const ROLE_FILTERS = [
  { value: '', label: 'Todos' },
  { value: 'CUSTOMER', label: 'Clientes' },
  { value: 'COLLABORATOR', label: 'Colaboradores' },
  { value: 'ADMIN', label: 'Administradores' },
];
const empty = {
  name: '',
  email: '',
  phone: '',
  role: 'CUSTOMER',
  permissions: [],
  clientId: '',
  verification: '',
  identityDocument: '',
};

// Tope de páginas que se recorren al buscar: el backend pagina de a 20 y no filtra por texto.
const SEARCH_PAGE_LIMIT = 50;

/** Minúsculas y sin tildes, para que "lucia" encuentre "Lucía". */
function normalize(text) {
  return (text || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
}

function matches(user, query) {
  return [user.name, user.email, user.phone].some((value) => normalize(value).includes(query));
}

/** Trae todas las páginas del rol elegido y filtra en el navegador. */
async function searchUsers(role, query, signal) {
  const found = [];
  for (let page = 0; page < SEARCH_PAGE_LIMIT; page += 1) {
    const result = await listUsers(role, page, signal);
    found.push(...result.content.filter((user) => matches(user, query)));
    if (result.last || result.content.length === 0) break;
  }
  return { content: found, last: true };
}

function errorText(failure) {
  return [failure.message, ...Object.values(failure.body?.errors || {})].join('. ');
}

function accessInfo(user) {
  if (user.status === 'ACTIVE') return ['Habilitado', 'success'];
  return user.hasAccess ? ['Deshabilitado', 'neutral'] : ['Pendiente de activación', 'warning'];
}

/** Alta y edición en un modal: los datos de la cuenta y, al editar, el cambio verificado de correo. */
function UserForm({ user, isSelf, busy, error, onSave, onEmailChange, onCancel }) {
  const [draft, setDraft] = useState(() => user ? { ...user, phone: user.phone || '', identityDocument: user.identityDocument || '', verification: '' } : { ...empty });
  const [clientSearch, setClientSearch] = useState('');
  const [candidates, setCandidates] = useState([]);
  const [searchError, setSearchError] = useState('');
  const [newEmail, setNewEmail] = useState('');
  const [emailError, setEmailError] = useState('');
  const [emailSent, setEmailSent] = useState('');
  const editing = Boolean(user);
  const title = editing ? 'Editar usuario' : 'Nuevo usuario';
  const selectingClient = !editing && draft.role === 'CUSTOMER';
  const dirty = newEmail.trim() !== '' || JSON.stringify(draft)
    !== JSON.stringify(user ? { ...user, phone: user.phone || '', identityDocument: user.identityDocument || '', verification: '' } : empty);

  useEffect(() => {
    if (!selectingClient) return undefined;
    const controller = new AbortController();
    findClients(clientSearch, controller.signal)
      .then((data) => setCandidates(data.content))
      .catch((failure) => {
        if (!controller.signal.aborted) setSearchError(failure.message);
      });
    return () => controller.abort();
  }, [clientSearch, selectingClient]);

  const change = (key, value) => setDraft((current) => ({ ...current, [key]: value }));

  function submit(event) {
    event.preventDefault();
    onSave({
      ...draft, phone: draft.phone || null, clientId: editing ? null : draft.clientId || null,
      identityDocument: draft.role === 'CUSTOMER' ? draft.identityDocument.trim() || null : null,
    });
  }

  async function sendEmailChange() {
    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(newEmail.trim())) {
      setEmailError('Escribí un correo válido.');
      return;
    }
    setEmailError('');
    setEmailSent('');
    const email = newEmail.trim();
    if (await onEmailChange(email)) {
      setNewEmail('');
      setEmailSent(`Enviamos el enlace de verificación a ${email}.`);
    }
  }

  return (
    <Dialog title={title} onClose={onCancel} busy={busy} size="lg" variant="fullscreen" dirty={dirty}
      description={editing ? user.email : 'La persona recibe un enlace por correo para activar su cuenta.'}>
      <form className="user-form" onSubmit={submit} aria-label={title}>
        <fieldset disabled={busy}>
          <legend className="sr-only">Datos de la cuenta</legend>
          <label className="admin-field">Nombre
            <input required maxLength={100} value={draft.name || ''} data-autofocus
              onChange={(event) => change('name', event.target.value)} />
          </label>
          {editing ? (
            <div className="user-email">
              <p className="admin-field">Correo de acceso <span className="user-email__current">{draft.email}</span></p>
              <label className="admin-field">Nuevo correo <small>Opcional</small>
                <input type="email" maxLength={254} value={newEmail} aria-invalid={Boolean(emailError)}
                  onChange={(event) => { setNewEmail(event.target.value); setEmailError(''); }} />
              </label>
              {emailError && <p role="alert" className="admin-alert">{emailError}</p>}
              {emailSent && <p role="status" className="admin-callout">{emailSent}</p>}
              <p className="admin-muted">
                Le enviamos un enlace a la nueva dirección; el correo actual sigue vigente hasta que lo confirme.
                La identidad de Google se conserva.
              </p>
              <Button variant="secondary" disabled={busy || !newEmail.trim()} onClick={sendEmailChange}>
                Enviar verificación
              </Button>
            </div>
          ) : (
            <label className="admin-field">Correo de acceso
              <input type="email" required maxLength={254} value={draft.email}
                onChange={(event) => change('email', event.target.value)} />
            </label>
          )}
          <label className="admin-field">Teléfono <small>Opcional</small>
            <input type="tel" pattern="\+?[0-9]{8,15}" value={draft.phone || ''} placeholder="099123456"
              onChange={(event) => change('phone', event.target.value)} />
          </label>
          {draft.role === 'CUSTOMER' && (
            <label className="admin-field">Cédula de identidad <small>Opcional</small>
              <input inputMode="numeric" maxLength={11} value={draft.identityDocument} autoComplete="off"
                pattern="[0-9][0-9.\s\-]{5,9}[0-9]" placeholder="1.234.567-8"
                title="Ingresá la cédula con 7 u 8 números, por ejemplo 1.234.567-8"
                onChange={(event) => change('identityDocument', event.target.value)} />
            </label>
          )}
          <label className="admin-field">Rol
            <select value={draft.role} disabled={isSelf}
              onChange={(event) => setDraft((current) => ({
                ...current, role: event.target.value, permissions: [], clientId: '', verification: '',
              }))}>
              {Object.entries(roles).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select>
            {isSelf && <small>No podés cambiar tu propio rol.</small>}
          </label>
          {draft.role === 'COLLABORATOR' && (
            <fieldset className="user-form__group">
              <legend>Funciones autorizadas</legend>
              {Object.entries(permissions).map(([value, label]) => (
                <label key={value} className="agenda-check">
                  <input type="checkbox" checked={draft.permissions.includes(value)}
                    onChange={(event) => change('permissions', event.target.checked
                      ? [...draft.permissions, value]
                      : draft.permissions.filter((permission) => permission !== value))} />
                  {label}
                </label>
              ))}
            </fieldset>
          )}
          {selectingClient && (
            <fieldset className="user-form__group">
              <legend>Cliente existente <small>Opcional</small></legend>
              <label className="admin-field">Buscar cliente por nombre
                <input value={clientSearch} onChange={(event) => setClientSearch(event.target.value)} />
              </label>
              {searchError && <p role="alert" className="admin-alert">{searchError}</p>}
              <label className="admin-field">Cliente
                <select value={draft.clientId} onChange={(event) => change('clientId', event.target.value)}>
                  <option value="">Crear cliente nuevo</option>
                  {candidates.map((client) => (
                    <option key={client.id} value={client.id}>
                      {client.name} — {client.phone || 'Sin teléfono'}
                    </option>
                  ))}
                </select>
              </label>
              {draft.clientId && (
                <label className="admin-field">Cómo verificaste la identidad
                  <textarea required minLength={10} maxLength={500} rows={3} value={draft.verification}
                    onChange={(event) => change('verification', event.target.value)} />
                </label>
              )}
              <p className="admin-muted">No se vinculan clientes automáticamente por coincidencia de correo.</p>
            </fieldset>
          )}
        </fieldset>
        {error && <p role="alert" className="admin-alert">{error}</p>}
        <div className="admin-dialog__footer admin-dialog__footer--split">
          <Button variant="secondary" data-dialog-dismiss disabled={busy}>Cancelar</Button>
          <Button type="submit" disabled={busy}>
            {busy ? 'Guardando…' : editing ? 'Guardar cambios' : 'Crear y enviar invitación'}
          </Button>
        </div>
      </form>
    </Dialog>
  );
}

function StatusConfirmation({ user, busy, error, onCancel, onConfirm }) {
  const enabling = user.status !== 'ACTIVE';
  return (
    <Dialog title={`${enabling ? 'Habilitar' : 'Deshabilitar'} acceso`} description={user.name || user.email}
      onClose={onCancel} busy={busy} mobileClose={false} footerLayout="split"
      footer={<>
        <Button variant="secondary" disabled={busy} onClick={onCancel} data-autofocus>Cancelar</Button>
        <Button variant={enabling ? 'primary' : 'danger'} disabled={busy} onClick={onConfirm}>
          {busy ? 'Guardando…' : enabling ? 'Confirmar habilitación' : 'Confirmar deshabilitación'}
        </Button>
      </>}>
      <p className={enabling ? 'admin-muted' : 'admin-warning'}>{enabling
        ? 'Esta cuenta podrá volver a ingresar al sistema con sus permisos actuales.'
        : 'Esta cuenta no podrá ingresar ni seguir usando su sesión. Sus datos, reservas e historial se conservan y podés volver a habilitarla.'}</p>
      {error && <p role="alert" className="admin-alert">{error}</p>}
    </Dialog>
  );
}

function Users() {
  const { profile } = useAuth();
  const [role, setRole] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState(null);
  // undefined: modal cerrado; null: usuario nuevo; objeto: usuario en edición.
  const [editing, setEditing] = useState(undefined);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [dialogError, setDialogError] = useState('');
  const [notice, setNotice] = useState('');
  const [pendingStatus, setPendingStatus] = useState(null);
  const [revision, setRevision] = useState(0);
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState('');
  const [query, setQuery] = useState('');

  // Espera a que se deje de escribir para no pedir la lista en cada tecla.
  useEffect(() => {
    const timer = setTimeout(() => setQuery(normalize(search.trim())), 300);
    return () => clearTimeout(timer);
  }, [search]);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError('');
    (query ? searchUsers(role, query, controller.signal) : listUsers(role, page, controller.signal))
      .then((data) => { if (!controller.signal.aborted) setResult(data); })
      .catch((failure) => {
        if (!controller.signal.aborted) setError(failure.message);
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [role, page, query, revision]);

  /** Ejecuta una acción; en un modal el error se muestra adentro para no perder lo escrito. */
  async function run(action, message, inDialog = false) {
    setBusy(true);
    setError('');
    setDialogError('');
    setNotice('');
    try {
      await action();
      setNotice(message);
      setRevision((value) => value + 1);
      return true;
    } catch (failure) {
      (inDialog ? setDialogError : setError)(errorText(failure));
      return false;
    } finally {
      setBusy(false);
    }
  }

  function openForm(user) {
    setDialogError('');
    setEditing(user);
  }

  async function save(user) {
    const saved = await run(() => saveUser(user, editing?.id),
      editing ? 'Usuario actualizado.' : 'Cuenta registrada. Se envió el enlace de activación por correo.', true);
    if (saved) setEditing(undefined);
  }

  return (
    <section className="admin-page users-page">
      <PageHeading title="Usuarios y roles"
        description="Deshabilitar el acceso conserva los datos, reservas e historial de la cuenta." />
      <label className="user-search">
        <span className="sr-only">Buscar usuarios</span>
        <Icon name="search" size={18} />
        <input type="search" value={search} placeholder="Buscar por nombre, correo o teléfono"
          onChange={(event) => { setSearch(event.target.value); setPage(0); }} />
      </label>
      <div className="service-toolbar">
        <FilterChips label="Filtrar por rol" options={ROLE_FILTERS} value={role}
          onChange={(value) => { setRole(value); setPage(0); }} />
        <Button disabled={busy} onClick={() => openForm(null)}>
          <Icon name="plus" size={18} />
          Nuevo usuario
        </Button>
      </div>
      {error && <p role="alert" className="admin-alert">{error}</p>}
      {loading ? <p role="status">Cargando usuarios…</p> : result && (
        <>
          {result.content.length === 0
            ? <p className="admin-empty">{query
              ? `No encontramos usuarios para “${search.trim()}”.` : 'No hay usuarios para este filtro.'}</p>
            : <ul className="user-list" aria-label="Usuarios">
              {result.content.map((user) => {
                const [accessLabel, tone] = accessInfo(user);
                const name = user.name || 'Sin nombre';
                const isSelf = user.id === profile?.id;
                return (
                  <li key={user.id} className="user-card">
                    <div className="user-card__info">
                      <h2>{name}{isSelf && <small> (vos)</small>}</h2>
                      <p className="user-card__email">{user.email}</p>
                      <div className="user-card__badges">
                        <span className="user-card__role">{roles[user.role]}</span>
                        <StatusBadge tone={tone}>{accessLabel}</StatusBadge>
                      </div>
                    </div>
                    <div className="user-card__actions">
                      <Button variant="secondary" disabled={busy} aria-label={`Editar ${name}`}
                        onClick={() => openForm(user)}>Editar</Button>
                      {!user.hasAccess && (
                        <Button variant="ghost" disabled={busy} aria-label={`Reenviar activación a ${name}`}
                          onClick={() => run(() => inviteUser(user.id),
                            'Invitación enviada. Los enlaces anteriores dejaron de ser válidos.')}>
                          Reenviar activación
                        </Button>
                      )}
                      {user.hasAccess && !(isSelf && user.status === 'ACTIVE') && (
                        <Button variant="ghost" disabled={busy}
                          aria-label={`${user.status === 'ACTIVE' ? 'Deshabilitar' : 'Habilitar'} ${name}`}
                          onClick={() => { setDialogError(''); setPendingStatus(user); }}>
                          {user.status === 'ACTIVE' ? 'Deshabilitar' : 'Habilitar'}
                        </Button>
                      )}
                    </div>
                  </li>
                );
              })}
            </ul>}
          {!query && (page > 0 || !result.last) && <nav className="user-pagination" aria-label="Páginas de usuarios">
            <Button variant="secondary" disabled={page === 0 || busy} onClick={() => setPage((value) => value - 1)}>
              Anterior
            </Button>
            <span>Página {page + 1}</span>
            <Button variant="secondary" disabled={result.last || busy} onClick={() => setPage((value) => value + 1)}>
              Siguiente
            </Button>
          </nav>}
        </>
      )}
      <Toast message={notice} onDismiss={() => setNotice('')} />
      {editing !== undefined && (
        <UserForm key={editing?.id || 'new'} user={editing} isSelf={editing?.id === profile?.id} busy={busy}
          error={dialogError} onSave={save} onCancel={() => setEditing(undefined)}
          onEmailChange={(email) => run(() => requestEmailChange(editing.id, email),
            'Se envió el enlace de verificación al nuevo correo. El correo actual sigue vigente hasta confirmar.', true)} />
      )}
      {pendingStatus && (
        <StatusConfirmation user={pendingStatus} busy={busy} error={dialogError}
          onCancel={() => setPendingStatus(null)}
          onConfirm={async () => {
            const saved = await run(() => setUserEnabled(pendingStatus.id, pendingStatus.status !== 'ACTIVE'),
              pendingStatus.status === 'ACTIVE' ? 'Acceso deshabilitado.' : 'Acceso habilitado.', true);
            if (saved) setPendingStatus(null);
          }} />
      )}
    </section>
  );
}

export default function AdminUsersPage() {
  const { isAuthenticated, role } = useAuth();
  if (!isAuthenticated) return <Navigate to="/ingresar" replace />;
  if (role !== 'ADMIN')
    return (
      <section className="admin-page">
        <PageHeading title="Acceso restringido" description="No tenés permisos para administrar usuarios." />
      </section>
    );
  return <Users />;
}
