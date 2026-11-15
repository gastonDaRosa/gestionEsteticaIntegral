import { Outlet } from 'react-router-dom';
import usePageNavigation from '../hooks/usePageNavigation.js';
import Header from '../components/navigation/Header.jsx';
import Footer from '../components/Footer.jsx';
import GoogleOneTap from '../components/auth/GoogleOneTap.jsx';
import ErrorBoundary from '../components/ui/ErrorBoundary.jsx';
import ClientBottomNav from '../components/navigation/ClientBottomNav.jsx';
import { useAuth } from '../auth/AuthContext.jsx';
import '../styles/client.css';

export default function PublicLayout() {
  const main = usePageNavigation();
  const { isAuthenticated } = useAuth();

  return (
    <div className={`site-shell${isAuthenticated ? ' has-bottom-nav' : ''}`}>
      <a className="skip-link" href="#main-content">
        Saltar al contenido
      </a>
      <GoogleOneTap />
      <Header />
      <main id="main-content" ref={main} tabIndex={-1}>
        <ErrorBoundary inline>
          <Outlet />
        </ErrorBoundary>
      </main>
      <Footer />
      {isAuthenticated && <ClientBottomNav />}
    </div>
  );
}
