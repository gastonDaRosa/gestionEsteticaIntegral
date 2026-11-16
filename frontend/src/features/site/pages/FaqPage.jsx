import PageHeading from '../../../components/ui/PageHeading.jsx';
import EmptyState from '../../../components/ui/EmptyState.jsx';
import Button from '../../../components/ui/Button.jsx';

export default function FaqPage() {
  return (
    <section className="container page-section">
      <PageHeading title="Preguntas frecuentes" description="La información que necesitás." />
      <EmptyState title="Preguntas y respuestas próximamente">
        <p>En esta sección encontrarás información sobre los tratamientos y la atención.</p>
      </EmptyState>
      <div className="page-actions">
        <Button to="/contacto">Ir a contacto</Button>
      </div>
    </section>
  );
}
