import { Link } from 'react-router-dom';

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
            <Link to="/">Inicio</Link>
            <Link to="/tratamientos">Tratamientos</Link>
            <Link to="/reservar">Reservas</Link>
            <Link to="/packs">Packs</Link>
            <Link to="/contacto">Contacto</Link>
            <Link to="/preguntas-frecuentes">Preguntas frecuentes</Link>
            <Link to="/orientacion">Orientación inicial</Link>
          </div>
        </nav>
      </div>
    </footer>
  );
}
