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
  const { isAuthenticated, endSession } = useAuth();
  const links = isAuthenticated ? publicLinks : [...publicLinks, ['/ingresar', 'Ingresar']];
  const [menuOpen, setMenuOpen] = useState(false);
  const menuButton = useRef(null);

  function handleEscape(event) {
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
        </Link>
        {/* <Button to="/registrarse" className="header-register" onClick={() => setMenuOpen(false)}>
          Registrarse
        </Button> */}
        {isAuthenticated ? (
          <Button
            className="header-register"
            onClick={() => {
              endSession();
              setMenuOpen(false);
            }}
          >
            Salir
          </Button>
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
            <NavLink key={to} to={to} end={to === '/'} onClick={() => setMenuOpen(false)}>
              {label}
            </NavLink>
          ))}
        </nav>
      </div>
    </header>
  );
}
