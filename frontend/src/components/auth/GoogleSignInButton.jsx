import { useState } from 'react';
import { GoogleLogin } from '@react-oauth/google';
import { useLocation, useNavigate } from 'react-router-dom';
import { authenticateWithGoogle } from '../../api/authApi.js';
import { useAuth } from '../../auth/AuthContext.jsx';
import { roleFromToken } from '../../auth/tokenRole.js';
import { postLoginPath } from '../../auth/bookingReturnPath.js';
import Button from '../ui/Button.jsx';

export default function GoogleSignInButton({ mode = 'signin', returnTo, allowRegistration = true }) {
  const { startSession } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  // Si One Tap detectó una cuenta nueva, llega con el token para pedir el consentimiento acá
  const [pendingCredential, setPendingCredential] = useState(
    location.state?.pendingCredential ?? null
  );
  const [consentChecked, setConsentChecked] = useState(false);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  async function send(credential, consentAccepted) {
    setLoading(true);
    setError('');
    try {
      const authResponse = await authenticateWithGoogle(credential, consentAccepted);
      startSession(authResponse, credential);
      navigate(returnTo || postLoginPath(location.search, roleFromToken(authResponse.accessToken)), { replace: true });
    } catch (requestError) {
      if (requestError.code === 'CONSENT_REQUIRED' && allowRegistration) {
        setPendingCredential(credential);
      } else if (requestError.code === 'CONSENT_REQUIRED') {
        setError('Este acceso requiere una cuenta del personal previamente habilitada.');
      } else {
        setError(requestError.message || 'No se pudo ingresar con Google.');
      }
    } finally {
      setLoading(false);
    }
  }

  if (pendingCredential) {
    return (
      <div className="consent-box">
        <p>Para crear tu cuenta necesitamos tu consentimiento para tratar tus datos personales.</p>
        <label className="consent-check">
          <input
            type="checkbox"
            checked={consentChecked}
            onChange={(event) => setConsentChecked(event.target.checked)}
          />
          <span>
            Leí y acepto la{' '}
            <a href="/privacidad" target="_blank" rel="noreferrer">
              política de privacidad
            </a>
            .
          </span>
        </label>
        {error && (
          <p className="form-error" role="alert">
            {error}
          </p>
        )}
        <Button disabled={!consentChecked || loading} onClick={() => send(pendingCredential, true)}>
          {loading ? 'Creando cuenta…' : 'Crear cuenta'}
        </Button>
        <Button variant="secondary" onClick={() => setPendingCredential(null)}>
          Cancelar
        </Button>
      </div>
    );
  }

  return (
    <div className="google-signin">
      <GoogleLogin
        onSuccess={({ credential }) => send(credential, false)}
        onError={() => setError('Google no pudo completar el ingreso.')}
        text={mode === 'signup' ? 'signup_with' : 'signin_with'}
        locale="es"
        width="320"
      />
      {loading && <p aria-live="polite">Ingresando…</p>}
      {error && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}
    </div>
  );
}
