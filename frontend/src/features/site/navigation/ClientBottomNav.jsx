import { NavLink } from 'react-router-dom';
import Icon from '../../../components/ui/Icon.jsx';
import { clientLinks } from './siteLinks.js';

/** Barra inferior para la clienta en el celular, igual que la del panel de administración. */
export default function ClientBottomNav() {
  return (
    <nav className="client-bottom-nav" aria-label="Accesos rápidos">
      {clientLinks.map((link) => (
        <NavLink key={link.to} to={link.to} end={link.end}>
          <span className="client-bottom-nav__icon"><Icon name={link.icon} size={20} /></span>
          {link.label}
        </NavLink>
      ))}
    </nav>
  );
}
