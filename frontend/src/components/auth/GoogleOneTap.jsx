import { useGoogleOneTapLogin } from '@react-oauth/google';
import { useLocation, useNavigate } from 'react-router-dom';
import { authenticateWithGoogle } from '../../api/authApi.js';
import { useAuth } from '../../auth/AuthContext.jsx';

const AUTH_PAGES = ['/ingresar', '/registrarse'];

/**
 * Aviso de Google en la esquina de la página para quien ya tiene sesión de Google en el navegador.
 * No abre ventanas. Si la cuenta es nueva, lleva a /registrarse para pedir el consentimiento.
 */
export default function GoogleOneTap() {
  const { isAuthenticated, startSession } = useAuth();
  const navigate = useNavigate();
  const { pathname } = useLocation();

  useGoogleOneTapLogin({
    disabled: isAuthenticated,
    use_fedcm_for_prompt: true,
    onSuccess: async ({ credential }) => {
      try {
        const authResponse = await authenticateWithGoogle(credential, false);
        startSession(authResponse);
        if (AUTH_PAGES.includes(pathname)) {
          navigate('/', { replace: true });
        }
      } catch (requestError) {
        if (requestError.code === 'CONSENT_REQUIRED') {
          navigate('/registrarse', { state: { pendingCredential: credential } });
        }
      }
    },
  });

  return null;
}
