import { Link, NavLink, Outlet } from 'react-router-dom';
import usePageNavigation from '../hooks/usePageNavigation.js';

const links = [
  ['/admin', 'Resumen'],
  ['/admin/servicios', 'Servicios'],
  ['/admin/agenda', 'Disponibilidad'],
  ['/admin/usuarios', 'Usuarios y roles'],
];

export default function AdminLayout() {
  const main = usePageNavigation();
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
        </div>
      </header>
      <div className="container admin-notice" role="note">
        Vista preliminar de navegación. El acceso con permisos estará disponible próximamente.
      </div>
      <nav className="container admin-navigation" aria-label="Navegación administrativa">
        {links.map(([to, label]) => (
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
