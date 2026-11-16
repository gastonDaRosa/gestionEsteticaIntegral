import PageHeading from '../../../components/ui/PageHeading.jsx';
import EmptyState from '../../../components/ui/EmptyState.jsx';
import TreatmentCatalog from './TreatmentCatalog.jsx';

export default function CatalogPage({ kind }) {
  const isPack = kind === 'pack';
  return (
    <section className="container page-section client-page">
      <PageHeading
        title={isPack ? 'Packs y cuponeras' : 'Tratamientos'}
        description={isPack ? 'Más momentos de bienestar.' : 'Elegí un tratamiento para ver los días y horarios libres.'}
      />
      {!isPack ? <TreatmentCatalog /> : <EmptyState title="Packs próximamente">
        <p>El catálogo estará disponible próximamente. Por ahora no hay información para mostrar.</p>
      </EmptyState>}
    </section>
  );
}
