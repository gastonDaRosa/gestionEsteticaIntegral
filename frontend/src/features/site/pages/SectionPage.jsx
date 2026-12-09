import PageHeading from '../../../components/ui/PageHeading.jsx';
import EmptyState from '../../../components/ui/EmptyState.jsx';

export default function SectionPage({ title, description }) {
  return (
    <section className="container page-section">
      <PageHeading title={title} description={description} />
      <EmptyState title="Próximamente">
        <p>Próximamente encontrarás esta sección disponible.</p>
      </EmptyState>
    </section>
  );
}
