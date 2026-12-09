import { useEffect, useState } from 'react';
import { confirmPasswordRecovery } from '../../../api/authApi.js';
import Button from '../../../components/ui/Button.jsx';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import Field from '../components/FormField.jsx';
import {
  INVALID_LINK_CODE,
  resetErrorsFromApi,
  tokenFromHash,
  validateNewPassword,
} from '../passwordRecovery.js';

const EMPTY_FORM = { password: '', confirmPassword: '' };

/** CU07 pasos 6 a 9: la clienta abre el enlace del email y elige una contraseña nueva. */
export default function ResetPasswordPage() {
  const [token] = useState(() => tokenFromHash(window.location.hash));
  useEffect(() => {
    // Saca el token de la barra de direcciones y del historial. La inicialización queda pura
    // porque StrictMode puede ejecutarla dos veces.
    window.history.replaceState(window.history.state, '', window.location.pathname + window.location.search);
  }, []);
  const [form, setForm] = useState(EMPTY_FORM);
  const [errors, setErrors] = useState({});
  const [loading, setLoading] = useState(false);
  const [done, setDone] = useState(false);
  const [invalidLink, setInvalidLink] = useState(!token);

  function update(event) {
    const { name, value } = event.target;
    setForm((current) => ({ ...current, [name]: value }));
    setErrors((current) => ({ ...current, [name]: undefined, form: undefined }));
  }

  async function submit(event) {
    event.preventDefault();
    if (loading) return;
    const validationErrors = validateNewPassword(form);
    setErrors(validationErrors);
    if (Object.keys(validationErrors).length > 0) return;

    setLoading(true);
    try {
      await confirmPasswordRecovery(token, form.password);
      setDone(true);
    } catch (requestError) {
      if (requestError.code === INVALID_LINK_CODE) {
        setInvalidLink(true);
      } else {
        setErrors(resetErrorsFromApi(requestError));
      }
    } finally {
      setLoading(false);
    }
  }

  return (
    <section className="container page-section auth-page">
      <PageHeading title="Elegir una contraseña nueva" description="Entre 8 y 72 caracteres, y que no contenga tu email." />
      <div role="status">
        {done && (
          <div className="notice notice--success">
            <p>Listo, cambiamos tu contraseña. Ya podés ingresar con la nueva.</p>
            <Button to="/ingresar">Ingresar</Button>
          </div>
        )}
      </div>
      {invalidLink && !done && (
        <div className="notice notice--warning" role="alert">
          <p>
            {token
              ? 'Este enlace ya se usó o venció. Los enlaces sirven una sola vez y duran 1 hora.'
              : 'Falta el enlace de recuperación. Abrí el enlace completo del email o pedí uno nuevo.'}
          </p>
          <Button to="/recuperar-acceso">Pedir un enlace nuevo</Button>
        </div>
      )}
      {!done && !invalidLink && (
        <form className="auth-form" onSubmit={submit} noValidate aria-label="Elegir una contraseña nueva">
          <Field
            id="password"
            label="Contraseña nueva"
            type="password"
            autoComplete="new-password"
            maxLength={72}
            value={form.password}
            onChange={update}
            error={errors.password}
            disabled={loading}
          />
          <Field
            id="confirmPassword"
            label="Repetir contraseña nueva"
            type="password"
            autoComplete="new-password"
            maxLength={72}
            value={form.confirmPassword}
            onChange={update}
            error={errors.confirmPassword}
            disabled={loading}
          />
          {errors.form && (
            <p className="form-error" role="alert">
              {errors.form}
            </p>
          )}
          <button type="submit" className="button button--primary" disabled={loading}>
            {loading ? 'Guardando…' : 'Guardar contraseña'}
          </button>
        </form>
      )}
    </section>
  );
}
