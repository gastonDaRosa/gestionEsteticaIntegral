import { Outlet, useLocation } from 'react-router-dom';
import usePageNavigation from '../../hooks/usePageNavigation.js';
import Header from './navigation/Header.jsx';
import Footer from './navigation/Footer.jsx';
import GoogleOneTap from '../auth/components/GoogleOneTap.jsx';
import EmailVerificationBanner from '../auth/components/EmailVerificationBanner.jsx';
import ErrorBoundary from '../../components/ui/ErrorBoundary.jsx';
import ClientBottomNav from './navigation/ClientBottomNav.jsx';
import { useAuth } from '../../auth/AuthContext.jsx';
import '../../styles/client.css';

export default function PublicLayout() {
  const main = usePageNavigation();
  const { isAuthenticated } = useAuth();
  const { pathname } = useLocation();
  // En las pantallas de la cuenta, el pie institucional repite la barra inferior: en el celular se oculta.
  const accountPage = isAuthenticated && /^\/(mis-turnos|mi-cuenta|mi-perfil|mis-cuponeras)(\/|$)/.test(pathname);

  return (
    <div className={`site-shell${isAuthenticated ? ' has-bottom-nav' : ''}${accountPage ? ' client-account-page' : ''}`}>
      <a className="skip-link" href="#main-content">
        Saltar al contenido
      </a>
      <GoogleOneTap />
      <Header />
      <main id="main-content" ref={main} tabIndex={-1}>
        <EmailVerificationBanner />
        <ErrorBoundary inline>
          <Outlet />
        </ErrorBoundary>
      </main>
      <Footer />
      {isAuthenticated && <ClientBottomNav />}
    </div>
  );
}
