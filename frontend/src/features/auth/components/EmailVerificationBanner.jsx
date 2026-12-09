import { useState } from 'react';
import { useLocation } from 'react-router-dom';
import { resendEmailVerification } from '../../../api/profileApi.js';
import { useAuth } from '../../../auth/AuthContext.jsx';

/**
 * Aviso para quien se registró con contraseña y todavía no abrió el enlace del mail.
 * No bloquea nada: la cuenta se usa igual. Desaparece solo cuando el perfil dice emailVerified.
 */
export default function EmailVerificationBanner() {
  const { isAuthenticated, profile } = useAuth();
  const { pathname } = useLocation();
  const [state, setState] = useState('idle'); // idle | sending | sent | error

  // `=== false`: un perfil viejo guardado sin el campo no muestra el aviso
  if (!isAuthenticated || profile?.emailVerified !== false || pathname === '/verificar-correo') return null;

  async function resend() {
    setState('sending');
    try {
      await resendEmailVerification();
      setState('sent');
    } catch {
      setState('error');
    }
  }

  return (
    <div className="container client-verify-banner">
      <div className="notice notice--warning">
        <p>
          Confirmá tu correo <strong>{profile.email}</strong> con el enlace que te mandamos. Así te llegan los avisos de
          tus turnos y podés recuperar la contraseña si la olvidás.
        </p>
        <div className="notice__actions">
          <button type="button" className="text-button" onClick={resend} disabled={state === 'sending' || state === 'sent'}>
            {state === 'sending' ? 'Enviando…' : 'Reenviar el enlace'}
          </button>
        </div>
        <p role="status" className="client-verify-banner__status">
          {state === 'sent' && 'Listo, revisá tu bandeja de entrada y la carpeta de spam.'}
          {state === 'error' && 'No pudimos reenviarlo. Probá de nuevo en unos minutos.'}
        </p>
      </div>
    </div>
  );
}
