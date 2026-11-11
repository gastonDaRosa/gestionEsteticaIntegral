import { useRef, useState } from 'react';
import { Link, NavLink } from 'react-router-dom';
import Button from '../ui/Button.jsx';
import logo from '../../assets/logo.png';
import { useAuth } from '../../auth/AuthContext.jsx';

const publicLinks = [
  ['/', 'Inicio'],
  ['/tratamientos', 'Tratamientos'],
  ['/packs', 'Packs'],
  ['/nosotros', 'Nosotros'],
  ['/contacto', 'Contacto'],
];
const adminLinks = [
  ['/admin', 'Resumen'], ['/admin/servicios', 'Servicios'],
  ['/admin/profesionales', 'Profesionales'], ['/admin/agenda', 'Disponibilidad'],
  ['/admin/transferencias', 'Transferencias'], ['/admin/turnos', 'Turnos'],
  ['/admin/usuarios', 'Usuarios y roles'],
];
export default function Header({ area = 'public' }) {
  const { isAuthenticated, profile, role, permissions = [], endSession } = useAuth();
  const isStaff = role === 'ADMIN' || role === 'COLLABORATOR';
  const collaboratorLinks = [
    ['/admin', 'Inicio panel'],
    ...(permissions.includes('MANAGE_SERVICES') ? [['/admin/servicios', 'Servicios']] : []),
    ...(permissions.includes('MANAGE_AGENDA') ? [['/admin/agenda', 'Disponibilidad']] : []),
    ['/admin/turnos', 'Mis turnos'],
    ['/admin/profesionales', 'Mis horarios'],
  ];
  const links = area === 'admin'
    ? role === 'ADMIN' ? adminLinks : collaboratorLinks
    : isAuthenticated
    ? [
        ['/mi-cuenta', 'Inicio'],
        ['/tratamientos', 'Tratamientos'],
        ['/packs', 'Packs'],
        // En el sitio público "Mis turnos" son las reservas propias, también para el personal.
        ['/mis-turnos', 'Mis turnos'],
        ['/mis-cuponeras', 'Cuponeras'],
      ]
    : [...publicLinks, ['/ingresar', 'Ingresar']];
  const hasQuickLink = area === 'admin' || (isAuthenticated && role === 'CUSTOMER');
  const [menuOpen, setMenuOpen] = useState(false);
  const menuButton = useRef(null);
  const accountMenu = useRef(null);

  function handleEscape(event) {
    if (event.key === 'Escape' && accountMenu.current?.open) {
      accountMenu.current.open = false;
      accountMenu.current.querySelector('summary')?.focus();
    }
    if (event.key === 'Escape' && menuOpen) {
      setMenuOpen(false);
      menuButton.current?.focus();
    }
  }

  return (
    <header className={`site-header${area === 'admin' ? ' site-header--panel' : ''}${role === 'ADMIN' ? ' site-header--admin'
      : role === 'COLLABORATOR' ? ' site-header--collaborator' : ''}`} onKeyDown={handleEscape}>
      <div className="container header-content">
        <Link
          to={area === 'admin' ? '/admin' : '/'}
          className="brand"
          onClick={() => setMenuOpen(false)}
          aria-label="Estética y Salud, inicio"
        >
          <img
            className="brand-logo"
            src={logo}
            alt="Estética & Salud por Leniza Acuña"
            width="1080"
            height="1080"
          />
          {isAuthenticated && (
            <span className="account-brand-copy">
              ESTÉTICA &amp; SALUD<small>por Leniza Acuña</small>
            </span>
          )}
        </Link>
        {hasQuickLink && <NavLink className="header-quick-link" to={links[0][0]} end>
          {links[0][1]}
        </NavLink>}
        {/* <Button to="/registrarse" className="header-register" onClick={() => setMenuOpen(false)}>
          Registrarse
        </Button> */}
        {isAuthenticated ? (
          <details ref={accountMenu} className="account-menu header-register">
            <summary>
              {profile?.firstName || 'Mi cuenta'}
            </summary>
            <div className="account-menu-items">
              {isStaff && <Link to="/admin" onClick={(event) => {
                event.currentTarget.closest('details').open = false;
                setMenuOpen(false);
              }}>{role === 'ADMIN' ? 'Panel de administrador' : 'Panel del colaborador'}</Link>}
              <Link
                to="/mi-perfil"
                onClick={(event) => {
                  event.currentTarget.closest('details').open = false;
                  setMenuOpen(false);
                }}
              >
                Mi perfil
              </Link>
              <button
                type="button"
                onClick={(event) => {
                  event.currentTarget.closest('details').open = false;
                  endSession();
                  setMenuOpen(false);
                }}
              >
                Salir
              </button>
            </div>
          </details>
        ) : (
          <Button to="/registrarse" className="header-register" onClick={() => setMenuOpen(false)}>
            Registrarse
          </Button>
        )}
        <button
          ref={menuButton}
          type="button"
          className="menu-toggle"
          aria-expanded={menuOpen}
          aria-controls={area === 'admin' ? 'admin-navigation' : 'public-navigation'}
          aria-label={menuOpen ? 'Cerrar menú' : 'Abrir menú'}
          onClick={() => setMenuOpen(!menuOpen)}
        >
          <span aria-hidden="true">{menuOpen ? '×' : '☰'}</span>
        </button>
        <nav
          id={area === 'admin' ? 'admin-navigation' : 'public-navigation'}
          className={`public-navigation${menuOpen ? ' is-open' : ''}`}
          aria-label={area === 'admin' ? 'Navegación administrativa' : 'Navegación principal'}
        >
          {area === 'admin' && <NavLink className="header-menu-home" to={links[0][0]}
            end onClick={() => setMenuOpen(false)}>{links[0][1]}</NavLink>}
          {(hasQuickLink ? links.slice(1) : links).map(([to, label]) => (
            <NavLink
              key={to}
              to={to}
              end={to === '/' || to === '/mi-cuenta' || to === '/admin'}
              onClick={() => setMenuOpen(false)}
            >
              {label}
            </NavLink>
          ))}
        </nav>
      </div>
    </header>
  );
}
