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
export default function Header() {
  const { isAuthenticated, profile, endSession } = useAuth();
  const links = isAuthenticated
    ? [
        ['/mi-cuenta', 'Inicio'],
        ['/tratamientos', 'Tratamientos'],
        ['/packs', 'Packs'],
        ['/mis-turnos', 'Mis turnos'],
        ['/mis-cuponeras', 'Cuponeras'],
      ]
    : [...publicLinks, ['/ingresar', 'Ingresar']];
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
    <header className="site-header" onKeyDown={handleEscape}>
      <div className="container header-content">
        <Link
          to="/"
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
        {/* <Button to="/registrarse" className="header-register" onClick={() => setMenuOpen(false)}>
          Registrarse
        </Button> */}
        {isAuthenticated ? (
          <details ref={accountMenu} className="account-menu header-register">
            <summary>
              {profile?.firstName || 'Mi cuenta'} <span aria-hidden="true">⌄</span>
            </summary>
            <div className="account-menu-items">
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
          aria-controls="public-navigation"
          aria-label={menuOpen ? 'Cerrar menú' : 'Abrir menú'}
          onClick={() => setMenuOpen(!menuOpen)}
        >
          <span aria-hidden="true">{menuOpen ? '×' : '☰'}</span>
        </button>
        <nav
          id="public-navigation"
          className={`public-navigation${menuOpen ? ' is-open' : ''}`}
          aria-label="Navegación principal"
        >
          {links.map(([to, label]) => (
            <NavLink
              key={to}
              to={to}
              end={to === '/' || to === '/mi-cuenta'}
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
