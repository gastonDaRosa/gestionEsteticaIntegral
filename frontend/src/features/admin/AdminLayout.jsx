import { Suspense, useEffect, useRef, useState } from 'react';
import { Link, Navigate, NavLink, Outlet, useLocation } from 'react-router-dom';
import usePageNavigation from '../../hooks/usePageNavigation.js';
import { useAuth } from '../../auth/AuthContext.jsx';
import { adminNavigation } from './adminNavigation.js';
import usePendingCount from './usePendingCount.js';
import Icon from '../../components/ui/Icon.jsx';
import logo from '../../assets/logo.png';
import '../../styles/admin-panel.css';
import ErrorBoundary from '../../components/ui/ErrorBoundary.jsx';
import InstallHint from '../../components/pwa/InstallHint.jsx';

function PendingBadge({ count }) {
  if (!count) return null;
  return <>
    <span className="nav-badge" aria-hidden="true">{count}</span>
    <span className="sr-only">, {count} por resolver</span>
  </>;
}

function StaffShell() {
  const main = usePageNavigation();
  const { pathname } = useLocation();
  const { role, permissions = [], profile, endSession } = useAuth();
  const isAdmin = role === 'ADMIN';
  const navigation = adminNavigation(role, permissions);
  const [pendingCount, refreshPending] = usePendingCount(true, isAdmin);
  const [menuOpen, setMenuOpen] = useState(false);
  const menuButton = useRef(null);
  const account = useRef(null);
  const firstName = profile?.firstName || (isAdmin ? 'Administración' : 'Mi cuenta');

  useEffect(() => { setMenuOpen(false); }, [pathname]);

  function closeMenu(returnFocus = false) {
    setMenuOpen(false);
    if (returnFocus) menuButton.current?.focus();
  }

  function handleKeyDown(event) {
    if (event.key !== 'Escape') return;
    if (account.current?.open) {
      account.current.open = false;
      account.current.querySelector('summary')?.focus();
    } else if (menuOpen) {
      closeMenu(true);
    }
  }

  const closeAccount = () => { if (account.current) account.current.open = false; };

  return (
    <div className="admin-shell" onKeyDown={handleKeyDown}>
      <a className="skip-link" href="#main-content">Saltar al contenido</a>
      <header className="admin-topbar">
        <Link to="/admin" className="admin-brand" aria-label="Estética y Salud, inicio del panel">
          <img src={logo} alt="" width="40" height="40" />
          <span className="admin-brand__copy">
            <strong>ESTÉTICA &amp; SALUD</strong>
            <small>{isAdmin ? 'Panel de administración' : 'Panel profesional'}</small>
          </span>
        </Link>
        <details ref={account} className="admin-account">
          <summary aria-label={`Cuenta de ${firstName}`}>{firstName.charAt(0).toUpperCase()}</summary>
          <div className="admin-account__menu">
            <Link to="/mi-perfil" onClick={closeAccount}><Icon name="person" size={18} />Mi perfil</Link>
            <Link to="/" onClick={closeAccount}><Icon name="external" size={18} />Ver el sitio</Link>
            <button type="button" onClick={() => { closeAccount(); endSession(); }}>
              <Icon name="logout" size={18} />Salir
            </button>
          </div>
        </details>
        <button
          ref={menuButton}
          type="button"
          className="icon-button admin-menu-toggle"
          aria-expanded={menuOpen}
          aria-controls="admin-navigation"
          aria-label={menuOpen ? 'Cerrar menú' : 'Abrir menú'}
          onClick={() => setMenuOpen((open) => !open)}
        >
          <Icon name={menuOpen ? 'close' : 'menu'} size={22} />
        </button>
      </header>

      <div className="admin-body">
        {/* El fondo solo cierra con el mouse; teclado y lectores usan el botón del menú o Escape. */}
        {menuOpen && <div className="admin-scrim" aria-hidden="true" onClick={() => closeMenu(true)} />}
        <aside id="admin-navigation" className={`admin-sidebar${menuOpen ? ' is-open' : ''}`}>
          <nav className="admin-nav" aria-label="Navegación administrativa">
            <div className="admin-nav__group">
              <h2 className="admin-nav__title">Día a día</h2>
              {navigation.daily.map((item) => (
                <NavLink key={item.to} to={item.to} end={item.end} onClick={() => closeMenu()}>
                  <Icon name={item.icon} />
                  {item.label}
                  {item.badge && <PendingBadge count={pendingCount} />}
                </NavLink>
              ))}
            </div>
            {navigation.settings.length > 0 && <div className="admin-nav__group">
              <h2 className="admin-nav__title">Configuración</h2>
              {navigation.settings.map((item) => (
                <NavLink key={item.to} to={item.to} onClick={() => closeMenu()}>
                  <Icon name={item.icon} />
                  {item.label}
                </NavLink>
              ))}
            </div>}
          </nav>
          <Link className="admin-sidebar__back" to="/">
            <Icon name="chevronLeft" size={18} />Volver al sitio público
          </Link>
        </aside>

        <main id="main-content" className="admin-main" ref={main} tabIndex={-1}>
          <InstallHint />
          <ErrorBoundary inline>
            {/* Cada sección del panel se descarga al entrar; el marco queda visible mientras tanto. */}
            <Suspense fallback={<p role="status">Cargando…</p>}>
              <Outlet context={{ refreshPending }} />
            </Suspense>
          </ErrorBoundary>
        </main>
      </div>

      <nav className="admin-bottom-nav" aria-label="Accesos rápidos">
        {navigation.daily.filter((item) => item.quick !== false).map((item) => (
          <NavLink key={item.to} to={item.to} end={item.end}>
            <span className="admin-bottom-nav__icon">
              <Icon name={item.icon} size={22} />
              {item.badge && <PendingBadge count={pendingCount} />}
            </span>
            {item.label}
          </NavLink>
        ))}
        <button type="button" aria-expanded={menuOpen} aria-controls="admin-navigation"
          onClick={() => setMenuOpen((open) => !open)}>
          <span className="admin-bottom-nav__icon"><Icon name="menu" size={22} /></span>
          Más
        </button>
      </nav>
    </div>
  );
}

function RestrictedAccess() {
  const main = usePageNavigation();
  const { endSession } = useAuth();
  return <main ref={main} tabIndex={-1} className="container page-section">
    <h1>Acceso restringido</h1>
    <p>Tu cuenta no tiene permisos para acceder a la administración.</p>
    <Link to="/mi-cuenta">Volver a mi cuenta</Link>
    <button type="button" onClick={endSession}>Ingresar con otra cuenta</button>
  </main>;
}

export default function AdminLayout() {
  const location = useLocation();
  const { isAuthenticated, role } = useAuth();
  if (!isAuthenticated) {
    return <Navigate to={'/admin/ingresar?returnTo=' + encodeURIComponent(location.pathname)} replace />;
  }
  if (role !== 'ADMIN' && role !== 'COLLABORATOR') return <RestrictedAccess />;
  return <StaffShell />;
}
