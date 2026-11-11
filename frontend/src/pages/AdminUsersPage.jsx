import { useEffect, useRef, useState } from 'react';
import { Navigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';
import {
  listUsers,
  saveUser,
  setUserEnabled,
  inviteUser,
  requestEmailChange,
  findClients,
} from '../api/usersApi.js';
import '../styles/admin-users.css';

const roles = { CUSTOMER: 'Cliente', ADMIN: 'Administrador', COLLABORATOR: 'Colaborador' };
const permissions = {
  MANAGE_SERVICES: 'Administrar servicios',
  MANAGE_AGENDA: 'Configurar disponibilidad',
};
const empty = {
  name: '',
  email: '',
  phone: '',
  role: 'CUSTOMER',
  permissions: [],
  clientId: '',
  verification: '',
};

function StatusConfirmation({ user, busy, error, onCancel, onConfirm }) {
  const dialog = useRef(null);
  const enabled = user.status !== 'ACTIVE';
  useEffect(() => {
    const element = dialog.current;
    const previousFocus = document.activeElement;
    element.showModal();
    return () => { element.close(); previousFocus?.focus(); };
  }, []);
  return <dialog ref={dialog} className="user-status-dialog" aria-labelledby="user-status-title"
    aria-describedby="user-status-description" onCancel={event => { event.preventDefault(); if (!busy) onCancel(); }}>
    <span className="user-status-dialog__badge">Acceso de usuario</span>
    <h2 id="user-status-title">{enabled ? 'Habilitar' : 'Deshabilitar'} acceso</h2>
    <p className="user-status-dialog__name">{user.name || user.email}</p>
    <p id="user-status-description">{enabled
      ? 'Esta cuenta podrá volver a ingresar al sistema con sus permisos actuales.'
      : 'Esta cuenta no podrá ingresar ni seguir utilizando su sesión. Sus datos e historial se conservarán.'}</p>
    {error && <p role="alert">{error}</p>}
    <div className="user-status-dialog__actions">
      <button type="button" className="button button--secondary" autoFocus disabled={busy} onClick={onCancel}>Cancelar</button>
      <button type="button" className="button button--primary" disabled={busy} onClick={onConfirm}>
        {busy ? 'Guardando…' : enabled ? 'Confirmar habilitación' : 'Confirmar deshabilitación'}
      </button>
    </div>
  </dialog>;
}

function Users() {
  const { profile } = useAuth();
  const [role, setRole] = useState('');
  const [page, setPage] = useState(0);
  const [result, setResult] = useState(null);
  const [draft, setDraft] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');
  const [pendingStatus, setPendingStatus] = useState(null);
  const [revision, setRevision] = useState(0);
  const [loading, setLoading] = useState(true);
  const [clientSearch, setClientSearch] = useState('');
  const [candidates, setCandidates] = useState([]);
  const [newEmail, setNewEmail] = useState('');
  const selectingClient = Boolean(draft && !draft.id && draft.role === 'CUSTOMER');
  useEffect(() => {
    if (!selectingClient) return undefined;
    const controller = new AbortController();
    findClients(clientSearch, controller.signal)
      .then((data) => setCandidates(data.content))
      .catch((e) => {
        if (e.name !== 'AbortError') setError(e.message);
      });
    return () => controller.abort();
  }, [clientSearch, selectingClient]);
  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError('');
    listUsers(role, page, controller.signal)
      .then(setResult)
      .catch((e) => {
        if (e.name !== 'AbortError') setError(e.message);
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, [role, page, revision]);
  async function run(action, message, close = false) {
    setBusy(true);
    setError('');
    setNotice('');
    try {
      await action();
      setNotice(message);
      if (close) setDraft(null);
      setRevision((v) => v + 1);
      return true;
    } catch (failure) {
      setError([failure.message, ...Object.values(failure.body?.errors || {})].join('. '));
      return false;
    } finally {
      setBusy(false);
    }
  }
  function submit(event) {
    event.preventDefault();
    run(
      () =>
        saveUser(
          {
            ...draft,
            phone: draft.phone || null,
            clientId: draft.id ? null : draft.clientId || null,
          },
          draft.id
        ),
      draft.id
        ? 'Usuario actualizado'
        : 'Cuenta registrada. Se envió el enlace de activación por correo.',
      true
    );
  }
  const change = (key, value) => setDraft((current) => ({ ...current, [key]: value }));
  return (
    <section className="admin-page users-page">
      <h1>Usuarios y roles</h1>
      <p>Deshabilitar el acceso conserva los datos y antecedentes del cliente.</p>
      <label>
        Filtrar por rol
        <select
          value={role}
          onChange={(e) => {
            setRole(e.target.value);
            setPage(0);
          }}
        >
          <option value="">Todos</option>
          {Object.entries(roles).map(([value, label]) => (
            <option key={value} value={value}>
              {label}
            </option>
          ))}
        </select>
      </label>
      <button
        disabled={busy}
        onClick={() => {
          setDraft({ ...empty });
          setError('');
        }}
      >
        Nuevo usuario
      </button>
      {error && !pendingStatus && <p role="alert">{error}</p>}
      {pendingStatus && <StatusConfirmation user={pendingStatus} busy={busy} error={error}
        onCancel={() => { setPendingStatus(null); setError(''); }}
        onConfirm={async () => {
          const saved = await run(() => setUserEnabled(pendingStatus.id, pendingStatus.status !== 'ACTIVE'), 'Estado de acceso actualizado');
          if (saved) setPendingStatus(null);
        }} />}
      {notice && <p role="status">{notice}</p>}
      {draft && (
        <form onSubmit={submit} aria-label={draft.id ? 'Editar usuario' : 'Nuevo usuario'}>
          <h2>{draft.id ? 'Editar usuario' : 'Nuevo usuario'}</h2>
          <fieldset disabled={busy}>
            <legend>Datos de la cuenta</legend>
            <label>
              Nombre
              <input
                required
                maxLength={100}
                value={draft.name || ''}
                onChange={(e) => change('name', e.target.value)}
              />
            </label>
            <label>
              Correo de acceso
              <input
                type="email"
                required
                maxLength={254}
                disabled={Boolean(draft.id)}
                value={draft.email}
                onChange={(e) => change('email', e.target.value)}
              />
            </label>
            {draft.id && (
              <p>
                El cambio de correo se verifica mediante un enlace enviado a la nueva dirección. La
                identidad de Google se conserva.
              </p>
            )}
            <label>
              Teléfono
              <input
                type="tel"
                pattern="\+?[0-9]{8,15}"
                value={draft.phone || ''}
                onChange={(e) => change('phone', e.target.value)}
              />
            </label>
            <label>
              Rol
              <select
                value={draft.role}
                disabled={draft.id === profile?.id}
                onChange={(e) =>
                  setDraft((v) => ({
                    ...v,
                    role: e.target.value,
                    permissions: [],
                    clientId: '',
                    verification: '',
                  }))
                }
              >
                {Object.entries(roles).map(([value, label]) => (
                  <option key={value} value={value}>
                    {label}
                  </option>
                ))}
              </select>
            </label>
            {draft.role === 'COLLABORATOR' && (
              <fieldset>
                <legend>Funciones autorizadas</legend>
                {Object.entries(permissions).map(([value, label]) => (
                  <label key={value}>
                    <input
                      type="checkbox"
                      checked={draft.permissions.includes(value)}
                      onChange={(e) =>
                        change(
                          'permissions',
                          e.target.checked
                            ? [...draft.permissions, value]
                            : draft.permissions.filter((p) => p !== value)
                        )
                      }
                    />
                    {label}
                  </label>
                ))}
              </fieldset>
            )}
            {!draft.id && draft.role === 'CUSTOMER' && (
              <fieldset>
                <legend>Cliente existente (opcional)</legend>
                <label>
                  Buscar cliente por nombre
                  <input value={clientSearch} onChange={(e) => setClientSearch(e.target.value)} />
                </label>
                <label>
                  Cliente
                  <select
                    value={draft.clientId}
                    onChange={(e) => change('clientId', e.target.value)}
                  >
                    <option value="">Crear cliente nuevo</option>
                    {candidates.map((client) => (
                      <option key={client.id} value={client.id}>
                        {client.name} — {client.phone || 'Sin teléfono'}
                      </option>
                    ))}
                  </select>
                </label>
                {draft.clientId && (
                  <label>
                    Cómo verificaste la identidad
                    <textarea
                      required
                      minLength={10}
                      maxLength={500}
                      value={draft.verification}
                      onChange={(e) => change('verification', e.target.value)}
                    />
                  </label>
                )}
                <p>No se vinculan clientes automáticamente por coincidencia de correo.</p>
              </fieldset>
            )}
            <button type="submit">{busy ? 'Guardando…' : 'Confirmar'}</button>
            <button type="button" onClick={() => setDraft(null)}>
              Cancelar
            </button>
          </fieldset>
        </form>
      )}
      {draft?.id && (
        <form
          aria-label="Cambiar correo de acceso"
          onSubmit={(event) => {
            event.preventDefault();
            run(
              () => requestEmailChange(draft.id, newEmail),
              'Se envió el enlace de verificación al nuevo correo. El correo actual sigue vigente hasta confirmar.'
            );
          }}
        >
          <fieldset disabled={busy}>
            <legend>Cambio verificado de correo (acceso local)</legend>
            <label>
              Nuevo correo
              <input
                type="email"
                required
                maxLength={254}
                value={newEmail}
                onChange={(e) => setNewEmail(e.target.value)}
              />
            </label>
            <button type="submit">Enviar verificación</button>
          </fieldset>
        </form>
      )}
      {loading ? (
        <p role="status">Cargando usuarios…</p>
      ) : (
        <>
          <div className="users-table">
            <table>
              <thead>
                <tr>
                  <th>Nombre</th>
                  <th>Correo</th>
                  <th>Rol</th>
                  <th>Acceso</th>
                  <th>Acciones</th>
                </tr>
              </thead>
              <tbody>
                {result?.content.map((user) => (
                  <tr key={user.id}>
                    <td>{user.name || 'Sin nombre'}</td>
                    <td>{user.email}</td>
                    <td>{roles[user.role]}</td>
                    <td>
                      {user.status === 'ACTIVE'
                        ? 'Habilitado'
                        : user.hasAccess
                          ? 'Deshabilitado'
                          : 'Pendiente de activación'}
                    </td>
                    <td>
                      <button
                        disabled={busy}
                        onClick={() => setDraft({ ...user, verification: '' })}
                      >
                        Editar
                      </button>
                      {user.hasAccess ? (
                        <button
                          disabled={busy || (user.id === profile?.id && user.status === 'ACTIVE')}
                          onClick={() => {
                            setError('');
                            setPendingStatus(user);
                          }}
                        >
                          {user.status === 'ACTIVE' ? 'Deshabilitar' : 'Habilitar'}
                        </button>
                      ) : (
                        <button
                          disabled={busy}
                          onClick={() =>
                            run(
                              () => inviteUser(user.id),
                              'Invitación enviada. Los enlaces anteriores dejaron de ser válidos.'
                            )
                          }
                        >
                          Reenviar activación
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {result?.content.length === 0 && <p>No hay usuarios para este filtro.</p>}
          <nav aria-label="Páginas de usuarios">
            <button disabled={page === 0 || busy} onClick={() => setPage((p) => p - 1)}>
              Anterior
            </button>
            <span>Página {page + 1}</span>
            <button disabled={!result || result.last || busy} onClick={() => setPage((p) => p + 1)}>
              Siguiente
            </button>
          </nav>
        </>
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
        <h1>Acceso restringido</h1>
        <p>No tenés permisos para administrar usuarios.</p>
      </section>
    );
  return <Users />;
}
