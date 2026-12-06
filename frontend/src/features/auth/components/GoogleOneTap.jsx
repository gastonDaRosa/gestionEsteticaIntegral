import { useGoogleOneTapLogin } from '@react-oauth/google';
import { useLocation, useNavigate } from 'react-router-dom';
import { authenticateWithGoogle } from '../../../api/authApi.js';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { homePathForRole } from '../../../auth/bookingReturnPath.js';
import { roleFromToken } from '../../../auth/tokenRole.js';

// Páginas sin aviso de Google:
// - las que ya muestran el botón: Google admite una sola configuración activa por página y,
//   si el aviso y el botón conviven, el último en inicializarse se queda con el ingreso;
// - las de recuperación y activación: ofrecer "entrá con Google" a quien está eligiendo
//   una contraseña confunde.
const PAGES_WITHOUT_ONE_TAP = [
  '/ingresar', '/registrarse',
  '/recuperar-acceso', '/restablecer-contrasena', '/activar-cuenta', '/verificar-correo',
];

/**
 * Aviso de Google en la esquina de la página para quien ya tiene sesión de Google en el navegador.
 * No abre ventanas. Si la cuenta es nueva, lleva a /registrarse para pedir el consentimiento.
 */
export default function GoogleOneTap() {
  const { isAuthenticated, startSession } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();

  useGoogleOneTapLogin({
    disabled: isAuthenticated || PAGES_WITHOUT_ONE_TAP.includes(location.pathname),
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
