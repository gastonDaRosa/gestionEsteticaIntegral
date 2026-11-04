import { Link, Navigate, Outlet } from 'react-router-dom';
import usePageNavigation from '../hooks/usePageNavigation.js';
import { useAuth } from '../auth/AuthContext.jsx';
import Header from '../components/navigation/Header.jsx';

export default function AdminLayout() {
  const main = usePageNavigation();
  const { isAuthenticated, role } = useAuth();
  if (!isAuthenticated || (role !== 'ADMIN' && role !== 'COLLABORATOR')) {
    return <Navigate to="/ingresar" replace />;
  }
  return (
    <div className="site-shell">
      <a className="skip-link" href="#main-content">
        Saltar al contenido
      </a>
      <Header area="admin" />
      <main id="main-content" ref={main} tabIndex={-1}>
        <Outlet />
      </main>
      <footer className="container site-footer">
        <Link className="back-link" to="/">
          Volver al sitio público
        </Link>
      </footer>
    </div>
  );
}
