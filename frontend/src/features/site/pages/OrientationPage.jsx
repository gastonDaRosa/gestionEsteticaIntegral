import PageHeading from '../../../components/ui/PageHeading.jsx';
import EmptyState from '../../../components/ui/EmptyState.jsx';
import InfoCard from '../../../components/ui/InfoCard.jsx';
import Button from '../../../components/ui/Button.jsx';

export default function OrientationPage() {
  return (
    <section className="container page-section">
      <PageHeading title="Orientación inicial" description="Contanos qué te interesa." />
      <EmptyState title="Orientación próximamente">
        <p>La orientación sobre tratamientos estará disponible próximamente.</p>
      </EmptyState>
      <div className="info-grid">
        <InfoCard title="Atención personalizada">
          <p>
            Una evaluación profesional permite conocer tus necesidades y elegir el cuidado adecuado.
          </p>
        </InfoCard>
        <InfoCard title="Conocé los tratamientos">
          <p>Podrás consultar las alternativas y sus condiciones cuando se publique el catálogo.</p>
        </InfoCard>
      </div>
      <div className="page-actions">
        <Button to="/tratamientos">Ver tratamientos</Button>
        <Button to="/contacto" variant="secondary">
          Ir a contacto
        </Button>
      </div>
    </section>
  );
}
