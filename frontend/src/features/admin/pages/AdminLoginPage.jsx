import { Link, Navigate, useLocation } from 'react-router-dom';
import { useAuth } from '../../../auth/AuthContext.jsx';
import { adminReturnPath, isStaffRole } from '../../../auth/bookingReturnPath.js';
import LocalLoginForm from '../../auth/components/LocalLoginForm.jsx';
import GoogleSignInButton from '../../auth/components/GoogleSignInButton.jsx';
import usePageNavigation from '../../../hooks/usePageNavigation.js';

export default function AdminLoginPage() {
  const main = usePageNavigation();
  const { isAuthenticated, role } = useAuth();
  const location = useLocation();
  const destination = adminReturnPath(location.search);
  if (isAuthenticated) return <Navigate to={isStaffRole(role) ? destination : '/mi-cuenta'} replace />;
  return <main ref={main} tabIndex={-1} className="container page-section auth-page">
    <h1>Ingreso del personal</h1>
    <p>Accedé con una cuenta habilitada para administrar el centro.</p>
    <GoogleSignInButton returnTo={destination} allowRegistration={false} />
    <p className="auth-divider"><span>o con tu email</span></p>
    <LocalLoginForm returnTo={destination} />
    <p className="auth-switch">Si necesitás acceso, solicitá una invitación al administrador.</p>
    <Link to="/">Volver al sitio público</Link>
  </main>;
}
