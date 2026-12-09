import { useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { loginDestination } from '../../../auth/bookingReturnPath.js';
import { loginWithPassword } from '../../../api/authApi.js';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { roleFromToken } from '../../../auth/tokenRole.js';
import Field from './FormField.jsx';

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

// Siempre el mismo mensaje: no revela si el email tiene cuenta ni si está bloqueada
const INVALID_CREDENTIALS = 'Email o contraseña incorrectos.';

function validate(form) {
  const errors = {};
  if (!EMAIL_PATTERN.test(form.email.trim())) errors.email = 'Ingresá un email válido.';
  if (!form.password) errors.password = 'Ingresá tu contraseña.';
  return errors;
}

function errorsFromApi(requestError) {
  if (requestError.status === 401) {
    return { form: INVALID_CREDENTIALS };
  }
  if (requestError.status === 400 && requestError.body?.errors) {
    return { ...requestError.body.errors };
  }
  return { form: 'No pudimos iniciar sesión. Probá de nuevo.' };
}

export default function LocalLoginForm({ returnTo }) {
  const { startSession } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [form, setForm] = useState({ email: '', password: '' });
  const [errors, setErrors] = useState({});
  const [loading, setLoading] = useState(false);

  function update(event) {
    const { name, value } = event.target;
    setForm((current) => ({ ...current, [name]: value }));
    setErrors((current) => ({ ...current, [name]: undefined, form: undefined }));
  }

  async function submit(event) {
    event.preventDefault();
    const validationErrors = validate(form);
    setErrors(validationErrors);
    if (Object.keys(validationErrors).length > 0) {
      return;
    }

    setLoading(true);
    try {
      const authResponse = await loginWithPassword({
        email: form.email.trim(),
        password: form.password,
      });
      // El login no trae el nombre: AuthContext lo pide a /users/me al iniciar la sesión
      startSession(authResponse, null);
      navigate(loginDestination(location.search, roleFromToken(authResponse.accessToken), returnTo), { replace: true });
    } catch (requestError) {
      setErrors(errorsFromApi(requestError));
      setForm((current) => ({ ...current, password: '' }));
    } finally {
      setLoading(false);
    }
  }

  return (
    <form className="auth-form" onSubmit={submit} noValidate>
      <Field
        id="email"
        label="Email"
        type="email"
        autoComplete="username"
        maxLength={254}
        value={form.email}
        onChange={update}
        error={errors.email}
      />
      <Field
        id="password"
        label="Contraseña"
        type="password"
        autoComplete="current-password"
        maxLength={72}
        value={form.password}
        onChange={update}
        error={errors.password}
      />
      <Link to="/recuperar-acceso" className="client-forgot-link">¿Olvidaste tu contraseña?</Link>
      {errors.form && (
        <p className="form-error" role="alert">
          {errors.form}
        </p>
      )}
      <button type="submit" className="button button--primary" disabled={loading}>
        {loading ? 'Ingresando…' : 'Ingresar'}
      </button>
    </form>
  );
}
