import { Link, NavLink, Navigate, Outlet, useLocation } from 'react-router-dom';
import usePageNavigation from '../hooks/usePageNavigation.js';
import { useAuth } from '../auth/AuthContext.jsx';

const links = [
  ['/admin', 'Resumen'],
  ['/admin/servicios', 'Servicios'],
  ['/admin/agenda', 'Disponibilidad'],
  ['/admin/usuarios', 'Usuarios y roles'],
];

export default function AdminLayout() {
  const main = usePageNavigation();
  const { isAuthenticated, role, permissions = [], endSession } = useAuth();
  const location = useLocation();
  if (!isAuthenticated) return <Navigate to={'/admin/ingresar?returnTo=' + encodeURIComponent(location.pathname)} replace />;
  if (role !== 'ADMIN' && !(role === 'COLLABORATOR' && permissions.some(p => ['MANAGE_SERVICES', 'MANAGE_AGENDA'].includes(p)))) {
    return <main ref={main} tabIndex={-1} className="container page-section"><h1>Acceso restringido</h1>
      <p>Tu cuenta no tiene permisos para acceder a la administración.</p>
      <Link to="/mi-cuenta">Volver a mi cuenta</Link>
      <button onClick={endSession}>Ingresar con otra cuenta</button>
    </main>;
  }
  const visibleLinks = links.filter(([to]) => role === 'ADMIN' ||
    (role === 'COLLABORATOR' && (to === '/admin' ||
      (to === '/admin/servicios' && permissions.includes('MANAGE_SERVICES')) ||
      (to === '/admin/agenda' && permissions.includes('MANAGE_AGENDA')))));
  return (
    <div className="site-shell">
      <a className="skip-link" href="#main-content">
        Saltar al contenido
      </a>
      <header className="site-header">
        <div className="container admin-header">
          <Link to="/" className="admin-brand">
            Estética &amp; Salud
          </Link>
          <span>Administración</span>
          <button onClick={endSession}>Cerrar sesión</button>
        </div>
      </header>
      <nav className="container admin-navigation" aria-label="Navegación administrativa">
        {visibleLinks.map(([to, label]) => (
          <NavLink key={to} to={to} end={to === '/admin'}>
            {label}
          </NavLink>
        ))}
      </nav>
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
