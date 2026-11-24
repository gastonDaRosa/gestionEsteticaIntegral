import { useGoogleOneTapLogin } from '@react-oauth/google';
import { useLocation, useNavigate } from 'react-router-dom';
import { authenticateWithGoogle } from '../../../api/authApi.js';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { homePathForRole } from '../../../auth/bookingReturnPath.js';
import { roleFromToken } from '../../../auth/tokenRole.js';

// Páginas que ya muestran el botón de Google. Google admite una sola configuración activa por
// página: si el aviso y el botón conviven, el último en inicializarse se queda con el ingreso.
const PAGES_WITH_GOOGLE_BUTTON = ['/ingresar', '/registrarse'];

/**
 * Aviso de Google en la esquina de la página para quien ya tiene sesión de Google en el navegador.
 * No abre ventanas. Si la cuenta es nueva, lleva a /registrarse para pedir el consentimiento.
 */
export default function GoogleOneTap() {
  const { isAuthenticated, startSession } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  useGoogleOneTapLogin({
    disabled: isAuthenticated || PAGES_WITH_GOOGLE_BUTTON.includes(location.pathname),
    use_fedcm_for_prompt: true,
    onSuccess: async ({ credential }) => {
      try {
        const authResponse = await authenticateWithGoogle(credential, false);
        startSession(authResponse, credential);
        navigate(location.pathname === '/reservar' ? location.pathname + location.search
          : homePathForRole(roleFromToken(authResponse.accessToken)), { replace: true });
      } catch (requestError) {
        if (requestError.code === 'CONSENT_REQUIRED') {
          navigate(location.pathname === '/reservar'
            ? '/registrarse?returnTo=' + encodeURIComponent(location.pathname + location.search)
            : '/registrarse', { state: { pendingCredential: credential } });
        }
      }
    },
  });

  return null;
}
