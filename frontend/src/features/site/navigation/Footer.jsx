import { Link } from 'react-router-dom';
import { visitorLinks } from './siteLinks.js';

export default function Footer() {
  return (
    <footer className="site-footer container">
      <p className="brand-quote">“La belleza también es salud, y empieza con vos.”</p>
      <div className="footer-content">
        <div>
          <strong>ESTÉTICA &amp; SALUD</strong>
          <p className="footer-signature">por Leniza Acuña</p>
        </div>
        <nav aria-label="Enlaces del pie de página">
          <h2>Enlaces útiles</h2>
          <div className="footer-links">
            {visitorLinks.map((link) => <Link key={link.to} to={link.to}>{link.label}</Link>)}
            <Link to="/privacidad">Política de privacidad</Link>
          </div>
        </nav>
      </div>
    </footer>
  );
}
