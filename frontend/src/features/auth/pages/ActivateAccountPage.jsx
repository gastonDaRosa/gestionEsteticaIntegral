import { useEffect, useState } from 'react';
import { activateAccount } from '../../../api/usersApi.js';
import Button from '../../../components/ui/Button.jsx';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import Field from '../components/FormField.jsx';
import { resetErrorsFromApi, tokenFromHash, validateNewPassword } from '../passwordRecovery.js';

const EMPTY_FORM = { password: '', confirmPassword: '' };
const INVALID_LINK_MESSAGE = 'El enlace no es válido o venció';

/** El enlace ya no sirve: venció, se usó o la cuenta ya tiene acceso. */
function isInvalidLink(requestError) {
  return requestError.code === 'INVALID_INVITATION'
    || (requestError.code === 'ACCOUNT_RULE'
      && /no es válido o venció|ya tiene acceso|cambió su correo/.test(requestError.message || ''));
}

/**
 * CU06: la persona invitada por la administradora (o que pidió cambiar su correo) abre el
 * enlace del mail y elige su contraseña. Mismo diseño que "Elegir una contraseña nueva" (CU07).
 */
export default function ActivateAccountPage() {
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
      await activateAccount(token, form.password);
      setDone(true);
    } catch (requestError) {
      if (isInvalidLink(requestError)) {
        setInvalidLink(true);
      } else if (/contener tu email/.test(requestError.message || '')) {
        setErrors({ password: 'La contraseña no puede contener tu email. Elegí otra.' });
      } else {
        setErrors(resetErrorsFromApi(requestError));
      }
    } finally {
      setLoading(false);
    }
  }

  return (
    <section className="container page-section auth-page">
      <PageHeading
        title="Activar tu cuenta"
        description="Elegí una contraseña para ingresar a Estética & Salud. Entre 8 y 72 caracteres, y que no contenga tu email."
      />
      <div role="status">
        {done && (
          <div className="notice notice--success">
            <p>Listo, tu cuenta quedó activada. Ya podés ingresar con tu correo y la contraseña que elegiste.</p>
            <Button to="/ingresar">Iniciar sesión</Button>
          </div>
        )}
      </div>
      {invalidLink && !done && (
        <div className="notice notice--warning" role="alert">
          <p>
            {token
              ? `${INVALID_LINK_MESSAGE}. Los enlaces sirven una sola vez y duran 24 horas.`
              : 'Falta el enlace de activación. Abrí el enlace completo del email.'}
            {' '}Pedile al salón que te envíe uno nuevo. Si ya activaste tu cuenta, ingresá normalmente.
          </p>
          <div className="notice__actions">
            <Button to="/ingresar">Ingresar</Button>
            <Button to="/recuperar-acceso" variant="secondary">Olvidé mi contraseña</Button>
          </div>
        </div>
      )}
      {!done && !invalidLink && (
        <form className="auth-form" onSubmit={submit} noValidate aria-label="Activar tu cuenta">
          <Field
            id="password"
            label="Contraseña"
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
            label="Repetir contraseña"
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
            {loading ? 'Activando…' : 'Activar cuenta'}
          </button>
        </form>
      )}
    </section>
  );
}
