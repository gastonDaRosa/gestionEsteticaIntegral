import { useEffect, useRef, useState } from 'react';
import { Link, NavLink } from 'react-router-dom';
import Button from '../../../components/ui/Button.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import logo from '../../../assets/logo.png';
import { useAuth } from '../../../auth/AuthContext.jsx';

import { clientLinks, visitorLinks } from './siteLinks.js';

const publicLinks = visitorLinks.map((link) => [link.to, link.label]);
// El perfil queda en el menú de la cuenta; en el celular está en la barra inferior.
const accountLinks = clientLinks.filter((link) => link.to !== '/mi-perfil').map((link) => [link.to, link.label]);
// Cabecera del sitio público. El panel tiene su propia barra en layouts/AdminLayout.jsx.
export default function Header() {
  const { isAuthenticated, profile, role, endSession } = useAuth();
  const isStaff = role === 'ADMIN' || role === 'COLLABORATOR';
  const links = isAuthenticated ? accountLinks : [...publicLinks, ['/ingresar', 'Ingresar']];
  const hasQuickLink = isAuthenticated && role === 'CUSTOMER';
  const [menuOpen, setMenuOpen] = useState(false);
  const menuButton = useRef(null);
  const accountMenu = useRef(null);

  // El menú de la cuenta es un <details>: el navegador lo abre y lo cierra solo con el círculo.
  // Se cierra también al tocar o hacer clic en cualquier otra parte de la página.
  useEffect(() => {
    function closeOnOutsidePointer(event) {
      const menu = accountMenu.current;
      if (menu?.open && !menu.contains(event.target)) menu.open = false;
    }
    document.addEventListener('pointerdown', closeOnOutsidePointer);
    return () => document.removeEventListener('pointerdown', closeOnOutsidePointer);
  }, []);

  function closeAccountMenu(event) {
    event.currentTarget.closest('details').open = false;
    setMenuOpen(false);
  }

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
    <header className={`site-header${role === 'ADMIN' ? ' site-header--admin'
      : role === 'COLLABORATOR' ? ' site-header--collaborator' : ''}`} onKeyDown={handleEscape}>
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
        {hasQuickLink && <NavLink className="header-quick-link" to={links[0][0]} end>
          {links[0][1]}
        </NavLink>}
        {isAuthenticated ? (
          <details ref={accountMenu} className="account-menu header-register">
            {/* Igual que en el panel: la inicial en un círculo; el nombre completo queda para lectores de pantalla. */}
            <summary aria-label={profile?.firstName ? `Cuenta de ${profile.firstName}` : 'Mi cuenta'}>
              {(profile?.firstName || 'M').charAt(0).toUpperCase()}
            </summary>
            <div className="account-menu-items">
              {isStaff && <Link to="/admin" onClick={closeAccountMenu}>
                <Icon name="shield" size={18} />{role === 'ADMIN' ? 'Panel de administrador' : 'Panel del colaborador'}
              </Link>}
              <Link to="/mi-perfil" onClick={closeAccountMenu}><Icon name="person" size={18} />Mi perfil</Link>
              <button type="button" onClick={(event) => { closeAccountMenu(event); endSession(); }}>
                <Icon name="logout" size={18} />Salir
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
          {(hasQuickLink ? links.slice(1) : links).map(([to, label]) => (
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
