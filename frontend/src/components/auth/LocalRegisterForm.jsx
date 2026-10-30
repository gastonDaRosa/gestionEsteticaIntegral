import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { registerWithPassword } from '../../api/authApi.js';
import { useAuth } from '../../auth/AuthContext.jsx';

const EMPTY_FORM = {
  firstName: '',
  lastName: '',
  email: '',
  phone: '',
  password: '',
  confirmPassword: '',
  consent: false,
};

const PHONE_PATTERN = /^\+?[0-9]{8,15}$/;

// El backend devuelve el error de "contraseña con el email" con este nombre de campo
const BACKEND_FIELDS = { passwordUnrelatedToEmail: 'password', consentAccepted: 'consent' };

const CONFLICT_MESSAGES = {
  ACCOUNT_USES_PASSWORD: [
    'email',
    'Ya tenés una cuenta con este email. Ingresá con tu contraseña.',
  ],
  ACCOUNT_USES_GOOGLE: ['email', 'Ya tenés una cuenta con este email. Ingresá con Google.'],
  ACCOUNT_PENDING_INVITATION: [
    'email',
    'El salón ya creó una cuenta con este email. Revisá tu invitación o comunicate con nosotros.',
  ],
  PHONE_ALREADY_REGISTERED: [
    'phone',
    'Este teléfono ya está registrado. Si ya sos clienta del salón, comunicate con nosotros.',
  ],
};

function normalizePhone(phone) {
  return phone.replace(/[\s-]/g, '');
}

/** Las mismas reglas que RegisterRequest, para avisar antes de enviar. El backend vuelve a validar. */
function validate(form) {
  const errors = {};
  if (!form.firstName.trim()) errors.firstName = 'Ingresá tu nombre.';
  if (!form.lastName.trim()) errors.lastName = 'Ingresá tu apellido.';
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim()))
    errors.email = 'Ingresá un email válido.';
  if (!PHONE_PATTERN.test(normalizePhone(form.phone))) {
    errors.phone = 'Ingresá un teléfono de 8 a 15 números, por ejemplo 099123456.';
  }
  if (form.password.length < 8 || form.password.length > 72) {
    errors.password = 'La contraseña debe tener entre 8 y 72 caracteres.';
  }
  if (form.confirmPassword !== form.password)
    errors.confirmPassword = 'Las contraseñas no coinciden.';
  if (!form.consent) errors.consent = 'Necesitamos tu consentimiento para crear la cuenta.';
  return errors;
}

function errorsFromApi(requestError) {
  if (requestError.status === 409 && CONFLICT_MESSAGES[requestError.code]) {
    const [field, message] = CONFLICT_MESSAGES[requestError.code];
    return { [field]: message };
  }
  if (requestError.status === 400 && requestError.body?.errors) {
    return Object.fromEntries(
      Object.entries(requestError.body.errors).map(([field, message]) => [
        BACKEND_FIELDS[field] ?? field,
        message,
      ])
    );
  }
  return { form: requestError.message || 'No pudimos crear la cuenta. Probá de nuevo.' };
}

function Field({ id, label, error, ...inputProps }) {
  return (
    <div className="form-field">
      <label htmlFor={id}>{label}</label>
      <input
        id={id}
        name={id}
        aria-invalid={Boolean(error)}
        aria-describedby={error ? `${id}-error` : undefined}
        {...inputProps}
      />
      {error && (
        <p id={`${id}-error`} className="form-field-error">
          {error}
        </p>
      )}
    </div>
  );
}

export default function LocalRegisterForm() {
  const { startSession } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState(EMPTY_FORM);
  const [errors, setErrors] = useState({});
  const [loading, setLoading] = useState(false);

  function update(event) {
    const { name, type, checked, value } = event.target;
    setForm((current) => ({ ...current, [name]: type === 'checkbox' ? checked : value }));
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
      const authResponse = await registerWithPassword({
        firstName: form.firstName.trim(),
        lastName: form.lastName.trim(),
        email: form.email.trim(),
        phone: normalizePhone(form.phone),
        password: form.password,
      });
      startSession(authResponse, { firstName: form.firstName.trim() });
      navigate('/mi-cuenta', { replace: true });
    } catch (requestError) {
      setErrors(errorsFromApi(requestError));
    } finally {
      setLoading(false);
    }
  }

  return (
    <form className="register-form" onSubmit={submit} noValidate>
      <div className="form-row">
        <Field
          id="firstName"
          label="Nombre"
          autoComplete="given-name"
          maxLength={80}
          value={form.firstName}
          onChange={update}
          error={errors.firstName}
        />
        <Field
          id="lastName"
          label="Apellido"
          autoComplete="family-name"
          maxLength={80}
          value={form.lastName}
          onChange={update}
          error={errors.lastName}
        />
      </div>
      <Field
        id="email"
        label="Email"
        type="email"
        autoComplete="email"
        maxLength={254}
        value={form.email}
        onChange={update}
        error={errors.email}
      />
      <Field
        id="phone"
        label="Teléfono (WhatsApp)"
        type="tel"
        autoComplete="tel"
        inputMode="tel"
        placeholder="099123456"
        value={form.phone}
        onChange={update}
        error={errors.phone}
      />
      <Field
        id="password"
        label="Contraseña"
        type="password"
        autoComplete="new-password"
        maxLength={72}
        value={form.password}
        onChange={update}
        error={errors.password}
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
      />

      <div className="form-field">
        <label className="consent-check">
          <input
            type="checkbox"
            name="consent"
            checked={form.consent}
            onChange={update}
            aria-invalid={Boolean(errors.consent)}
            aria-describedby={errors.consent ? 'consent-error' : undefined}
          />
          <span>
            Leí y acepto la{' '}
            <a href="/privacidad" target="_blank" rel="noreferrer">
              política de privacidad
            </a>
            .
          </span>
        </label>
        {errors.consent && (
          <p id="consent-error" className="form-field-error">
            {errors.consent}
          </p>
        )}
      </div>

      {errors.form && (
        <p className="form-error" role="alert">
          {errors.form}
        </p>
      )}
      <button type="submit" className="button button--primary" disabled={loading}>
        {loading ? 'Creando cuenta…' : 'Crear cuenta'}
      </button>
    </form>
  );
}
