import PageHeading from '../../../components/ui/PageHeading.jsx';
import EmptyState from '../../../components/ui/EmptyState.jsx';
import Button from '../../../components/ui/Button.jsx';
import { useAuth } from '../../../auth/AuthContext.jsx';

const sections = {
  vouchers: [
    'Mis cuponeras',
    'Más oportunidades para cuidarte.',
    'Tus cuponeras, próximamente',
    'Pronto vas a poder consultar tus cuponeras y sus sesiones disponibles.',
  ],
};

export default function AccountSectionPage({ section }) {
  const { profile, endSession } = useAuth();
  if (section === 'profile') {
    const fullName = [profile?.firstName, profile?.lastName].filter(Boolean).join(' ');
    const rows = [['Nombre', fullName], ['Email', profile?.email], ['Teléfono', profile?.phone]]
      .filter(([, value]) => value);
    return (
      <section className="container page-section client-page">
        <PageHeading title="Mi perfil" description="Los datos con los que reservás en Estética & Salud." />
        <div className="detail-card">
          <h2 className="detail-card__title">Tus datos</h2>
          <dl>
            {rows.map(([label, value]) => <div key={label} className="copy-field">
              <dt>{label}</dt><dd>{value}</dd>
            </div>)}
          </dl>
        </div>
        <div className="client-profile-actions">
          <Button variant="secondary" to="/mis-turnos">Ver mis turnos</Button>
          <button type="button" className="text-button" onClick={endSession}>Cerrar sesión</button>
        </div>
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
        <Button to="/packs">Explorar packs</Button>
      </div>
    </section>
  );
}
