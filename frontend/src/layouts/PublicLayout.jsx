import { Outlet } from 'react-router-dom';
import usePageNavigation from '../hooks/usePageNavigation.js';
import Header from '../components/navigation/Header.jsx';
import Footer from '../components/Footer.jsx';
import GoogleOneTap from '../components/auth/GoogleOneTap.jsx';
import ErrorBoundary from '../components/ui/ErrorBoundary.jsx';

export default function PublicLayout() {
  const main = usePageNavigation();

  return (
    <div className="site-shell">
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
    </div>
  );
}
