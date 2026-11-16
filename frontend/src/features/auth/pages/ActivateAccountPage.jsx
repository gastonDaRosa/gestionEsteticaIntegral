import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { activateAccount } from '../../../api/usersApi.js';

export default function ActivateAccountPage() {
  const [token] = useState(() =>
    new URLSearchParams(window.location.hash.slice(1)).get('token') || ''
  );
  useEffect(() => {
    // Keep initialization pure: StrictMode can invoke it twice before committing.
    window.history.replaceState(window.history.state, '', window.location.pathname + window.location.search);
  }, []);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState(false);
  async function submit(event) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    if (data.get('password') !== data.get('confirmation')) {
      setError('Las contraseñas no coinciden');
      return;
    }
    setBusy(true);
    setError('');
    try {
      await activateAccount(token, data.get('password'));
      setDone(true);
    } catch (failure) {
      setError(failure.message);
    } finally {
      setBusy(false);
    }
  }
  return (
    <section className="container">
      <h1>Activar cuenta</h1>
      {done ? (
        <p role="status">
          Tu cuenta quedó activada. <Link to="/ingresar">Iniciar sesión</Link>
        </p>
      ) : (
        <form onSubmit={submit}>
          <p>Elegí una contraseña de entre 8 y 72 caracteres.</p>
          <fieldset disabled={busy || !token}>
            <legend>Tu contraseña</legend>
            <label>
              Contraseña
              <input
                name="password"
                type="password"
                autoComplete="new-password"
                required
                minLength={8}
                maxLength={72}
              />
            </label>
            <label>
              Repetir contraseña
              <input
                name="confirmation"
                type="password"
                autoComplete="new-password"
                required
                minLength={8}
                maxLength={72}
              />
            </label>
            <button type="submit">{busy ? 'Activando…' : 'Activar cuenta'}</button>
          </fieldset>
          {!token && (
            <p role="alert">
              Falta el enlace de activación. Solicitá una nueva invitación al administrador.
            </p>
          )}
        </form>
      )}
      {error && <p role="alert">{error}</p>}
    </section>
  );
}
