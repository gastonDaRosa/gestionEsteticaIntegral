import Button from '../components/ui/Button.jsx';
import { Link } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext.jsx';

const shortcuts = [
  ['/mis-turnos', 'Próximo turno', '◷'],
  ['/mis-turnos', 'Mis turnos', '☷'],
  ['/mis-cuponeras', 'Mis cuponeras', '◇'],
  ['/mi-perfil', 'Mi perfil', '♡'],
];
const categories = [
  ['Tratamientos faciales', 'Un momento para renovar tu piel.', 'facial'],
  ['Tratamientos corporales', 'Bienestar para todo tu cuerpo.', 'body'],
  ['Depilación', 'Encontrá el cuidado indicado para vos.', 'care'],
  ['Cuidado personal', 'Hacé espacio para tu bienestar.', 'personal'],
];

export default function AccountPage() {
  const { profile, role } = useAuth();
  const name = profile?.firstName;
  const staffBookingsPath = role === 'ADMIN' || role === 'COLLABORATOR'
    ? '/admin/turnos' : '/mis-turnos';
  return (
    <>
      <section className="account-hero" aria-labelledby="account-title">
        <div className="account-hero-copy">
          <p className="eyebrow">{name ? `HOLA, ${name}` : 'TU ESPACIO DE BIENESTAR'}</p>
          <h1 id="account-title">
            Qué bueno verte
            <br />
            de nuevo{name ? `, ${name}` : ''}
          </h1>
          <p>
            Tu próximo momento de bienestar empieza acá. Explorá nuestros tratamientos y encontrá el
            cuidado que necesitás.
          </p>
          <div className="hero-actions">
            <Button to="/reservar">Nueva reserva</Button>
            <Button to={staffBookingsPath} variant="secondary">
              Ver mis turnos <span aria-hidden="true">→</span>
            </Button>
            {(role === 'ADMIN' || role === 'COLLABORATOR')
              && <Button to="/admin/profesionales" variant="secondary">Gestionar horarios</Button>}
          </div>
        </div>
        <div
          className="account-hero-photo"
          aria-hidden="true"
        />
      </section>
      <section className="container account-section" aria-labelledby="account-shortcuts-title">
        <h2 id="account-shortcuts-title">Tu cuenta</h2>
        <div className="account-shortcuts">
          {shortcuts.map(([to, label, icon]) => (
            <Link className="account-shortcut" to={to === '/mis-turnos' ? staffBookingsPath : to} key={label}>
              <span className="account-icon" aria-hidden="true">
                {icon}
              </span>
              <span>{label}</span>
            </Link>
          ))}
        </div>
      </section>
      <section className="account-discover" aria-labelledby="account-discover-title">
        <div className="container">
          <div className="account-section-heading">
            <h2 id="account-discover-title">Encontrá tu próximo momento</h2>
            <Link to="/tratamientos">
              Ver todos <span aria-hidden="true">→</span>
            </Link>
          </div>
          <div className="account-treatment-grid">
            {categories.map(([title, description, image]) => (
              <article className="account-treatment" key={title}>
                <div className={`account-treatment-image treatment-${image}`} aria-hidden="true" />
                <div className="account-treatment-copy">
                  <h3>{title}</h3>
                  <p>{description}</p>
                  <Button to="/tratamientos">Explorar</Button>
                </div>
              </article>
            ))}
          </div>
        </div>
      </section>
      <section className="container account-section">
        <div className="account-wellbeing">
          <div>
            <h2>
              Tu bienestar es
              <br />
              nuestra prioridad
            </h2>
            <p>Regalate tiempo para vos. Te acompañamos en cada paso.</p>
            <Link to="/orientacion">
              Encontrá tu tratamiento <span aria-hidden="true">→</span>
            </Link>
          </div>
          <span className="account-flower" aria-hidden="true">
            ✳
          </span>
        </div>
      </section>
    </>
  );
}
