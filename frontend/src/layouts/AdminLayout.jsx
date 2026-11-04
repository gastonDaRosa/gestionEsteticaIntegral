import { Link, NavLink, Outlet } from 'react-router-dom';
import usePageNavigation from '../hooks/usePageNavigation.js';
import { useAuth } from '../auth/AuthContext.jsx';

const links = [
  ['/admin', 'Resumen'],
  ['/admin/servicios', 'Servicios'],
  ['/admin/profesionales', 'Profesionales'],
  ['/admin/agenda', 'Disponibilidad'],
  ['/admin/transferencias', 'Transferencias'],
  ['/admin/usuarios', 'Usuarios y roles'],
];

export default function AdminLayout() {
  const main = usePageNavigation();
  const { role } = useAuth();
  const visibleLinks = role === 'COLLABORATOR'
    ? [['/admin/profesionales', 'Mis horarios']] : links;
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
          <span>{role === 'ADMIN' ? 'Administración' : 'Área profesional'}</span>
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
