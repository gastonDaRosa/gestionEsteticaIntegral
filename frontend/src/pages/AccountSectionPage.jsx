import { Link } from 'react-router-dom';
import PageHeading from '../components/ui/PageHeading.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import Button from '../components/ui/Button.jsx';
import { useAuth } from '../auth/AuthContext.jsx';

const sections = {
  appointments: [
    'Mis turnos',
    'Todos tus momentos de bienestar en un solo lugar.',
    'Tus turnos, próximamente',
    'Estamos preparando la consulta y gestión de tus reservas.',
  ],
  vouchers: [
    'Mis cuponeras',
    'Más oportunidades para cuidarte.',
    'Tus cuponeras, próximamente',
    'Pronto vas a poder consultar tus cuponeras y sus sesiones disponibles.',
  ],
};

export default function AccountSectionPage({ section }) {
  const { profile } = useAuth();
  if (section === 'profile') {
    const fullName = [profile?.firstName, profile?.lastName].filter(Boolean).join(' ');
    return (
      <section className="container page-section">
        <PageHeading title="Mi perfil" description="Tu espacio personal en Estética & Salud." />
        <div className="empty-state">
          <h2>Datos de tu cuenta</h2>
          {fullName && <p>Nombre: {fullName}</p>}
          {profile?.email && <p>Email: {profile.email}</p>}
          <p>La edición de tu perfil estará disponible próximamente.</p>
        </div>
        <Link className="back-link" to="/mi-cuenta">
          Volver a mi cuenta
        </Link>
      </section>
    );
  }
  const [title, description, emptyTitle, message] = sections[section];
  return (
    <section className="container page-section">
      <PageHeading title={title} description={description} />
      <EmptyState title={emptyTitle}>
        <p>{message}</p>
      </EmptyState>
      <div className="hero-actions">
        <Button to={section === 'vouchers' ? '/packs' : '/reservar'}>
          {section === 'vouchers' ? 'Explorar packs' : 'Nueva reserva'}
        </Button>
        <Button to="/mi-cuenta" variant="secondary">
          Volver a mi cuenta
        </Button>
      </div>
    </section>
  );
}
