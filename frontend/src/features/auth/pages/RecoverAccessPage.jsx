import { useState } from 'react';
import { Link } from 'react-router-dom';
import { requestPasswordRecovery } from '../../../api/authApi.js';
import Button from '../../../components/ui/Button.jsx';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import Field from '../components/FormField.jsx';
import { isValidEmail } from '../passwordRecovery.js';

/**
 * CU07 pasos 1 a 5: la clienta pide el enlace para elegir una contraseña nueva.
 * La respuesta es la misma exista o no la cuenta (CU07 E1): la pantalla nunca dice si el email está registrado.
 */
export default function RecoverAccessPage() {
  const [email, setEmail] = useState('');
  const [errors, setErrors] = useState({});
  const [loading, setLoading] = useState(false);
  const [sent, setSent] = useState(false);

  function update(event) {
    setEmail(event.target.value);
    setErrors({});
  }

  async function submit(event) {
    event.preventDefault();
    if (loading) return;
    if (!isValidEmail(email)) {
      setErrors({ email: 'Ingresá el email con el que creaste tu cuenta.' });
      return;
    }
    setLoading(true);
    try {
      await requestPasswordRecovery(email.trim());
      setSent(true);
    } catch (requestError) {
      if (requestError.status === 400) {
        setErrors({ email: 'Ingresá un email válido.' });
      } else {
        setErrors({ form: requestError.message || 'No pudimos enviar el pedido. Probá de nuevo.' });
      }
    } finally {
      setLoading(false);
    }
  }

  return (
    <section className="container page-section auth-page">
      <PageHeading
        title="Recuperar el acceso"
        description="Te mandamos un enlace a tu email para que elijas una contraseña nueva."
      />
      <div role="status">
        {sent && (
          <div className="notice notice--success">
            <p>
              Si hay una cuenta con ese email, te llega un mensaje con el enlace en unos minutos.
              El enlace sirve una sola vez y vence en 1 hora.
            </p>
            <p>Si no lo ves, revisá la carpeta de correo no deseado.</p>
            <Button to="/ingresar" variant="secondary">Volver a ingresar</Button>
          </div>
        )}
      </div>
      {!sent && (
        <form className="auth-form" onSubmit={submit} noValidate aria-label="Recuperar el acceso">
          <Field
            id="email"
            label="Email"
            type="email"
            autoComplete="email"
            maxLength={254}
            value={email}
            onChange={update}
            error={errors.email}
            disabled={loading}
          />
          {errors.form && (
            <p className="form-error" role="alert">
              {errors.form}
            </p>
          )}
          <button type="submit" className="button button--primary" disabled={loading}>
            {loading ? 'Enviando…' : 'Enviarme el enlace'}
          </button>
        </form>
      )}
      <p className="auth-switch">
        Si ingresás con Google, usá el botón «Continuar con Google» en <Link to="/ingresar">Ingresar</Link>.
      </p>
    </section>
  );
}
