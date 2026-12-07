import { useEffect, useRef, useState } from 'react';
import { confirmEmailVerification } from '../../../api/authApi.js';
import Button from '../../../components/ui/Button.jsx';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { tokenFromHash } from '../passwordRecovery.js';

/** Errores del enlace: vencido, ya usado o inventado. */
export const INVALID_VERIFICATION_CODE = 'INVALID_VERIFICATION_TOKEN';

/** La clienta abre el enlace del mail de registro y queda verificado su correo. */
export default function VerifyEmailPage() {
  const { isAuthenticated, refreshProfile } = useAuth();
  const [token] = useState(() => tokenFromHash(window.location.hash));
  const [state, setState] = useState(token ? 'loading' : 'invalid'); // loading | done | invalid | error
  // StrictMode monta dos veces en desarrollo: el token es de un solo uso, se manda una sola vez
  const sent = useRef(false);

  useEffect(() => {
    // Saca el token de la barra de direcciones y del historial
    window.history.replaceState(window.history.state, '', window.location.pathname + window.location.search);
    if (!token || sent.current) return;
    sent.current = true;
    confirmEmailVerification(token)
      .then(() => {
        setState('done');
        refreshProfile?.();
      })
      .catch((requestError) => {
        setState(requestError.code === INVALID_VERIFICATION_CODE ? 'invalid' : 'error');
      });
  }, [token, refreshProfile]);

  return (
    <section className="container page-section auth-page">
      <PageHeading title="Confirmar tu correo" />
      <div role="status">
        {state === 'loading' && <p>Confirmando tu correo…</p>}
        {state === 'done' && (
          <div className="notice notice--success">
            <p>Listo, confirmamos tu correo. Ya te pueden llegar los avisos de tus turnos.</p>
            <Button to={isAuthenticated ? '/mis-turnos' : '/ingresar'}>
              {isAuthenticated ? 'Ver mis turnos' : 'Ingresar'}
            </Button>
          </div>
        )}
      </div>
      {state === 'invalid' && (
        <div className="notice notice--warning" role="alert">
          <p>
            {token
              ? 'Este enlace ya se usó o venció. Los enlaces sirven una sola vez y duran 24 horas.'
              : 'Falta el enlace de confirmación. Abrí el enlace completo del email.'}
            {' '}
            {isAuthenticated
              ? 'Si tu correo todavía no está confirmado, podés pedir otro enlace desde el aviso del sitio.'
              : 'Ingresá a tu cuenta para pedir otro enlace.'}
          </p>
          <Button to={isAuthenticated ? '/mis-turnos' : '/ingresar'}>
            {isAuthenticated ? 'Ir a mis turnos' : 'Ingresar'}
          </Button>
        </div>
      )}
      {state === 'error' && (
        <div className="notice notice--error" role="alert">
          <p>No pudimos confirmar tu correo. Revisá tu conexión y abrí el enlace otra vez.</p>
        </div>
      )}
    </section>
  );
}
