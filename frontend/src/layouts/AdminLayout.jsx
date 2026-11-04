import { Link, Navigate, Outlet, useLocation } from 'react-router-dom';
import usePageNavigation from '../hooks/usePageNavigation.js';
import { useAuth } from '../auth/AuthContext.jsx';
import Header from '../components/navigation/Header.jsx';

export default function AdminLayout() {
  const main = usePageNavigation();
  const location = useLocation();
  const { isAuthenticated, role, endSession } = useAuth();
  if (!isAuthenticated) {
    return <Navigate to={'/admin/ingresar?returnTo=' + encodeURIComponent(location.pathname)} replace />;
  }
  if (role !== 'ADMIN' && role !== 'COLLABORATOR') {
    return <main ref={main} tabIndex={-1} className="container page-section">
      <h1>Acceso restringido</h1>
      <p>Tu cuenta no tiene permisos para acceder a la administración.</p>
      <Link to="/mi-cuenta">Volver a mi cuenta</Link>
      <button type="button" onClick={endSession}>Ingresar con otra cuenta</button>
    </main>;
  }
  return (
    <div className="site-shell">
      <a className="skip-link" href="#main-content">Saltar al contenido</a>
      <Header area="admin" />
      <main id="main-content" ref={main} tabIndex={-1}>
        <Outlet />
      </main>
      <footer className="container site-footer">
        <Link className="back-link" to="/">Volver al sitio público</Link>
      </footer>
    </div>
  );
}
