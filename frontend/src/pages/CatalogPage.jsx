import PageHeading from '../components/ui/PageHeading.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';

export default function CatalogPage({ kind }) {
  const isPack = kind === 'pack';
  return (
    <section className="container page-section">
      <PageHeading
        title={isPack ? 'Packs y cuponeras' : 'Tratamientos'}
        description={isPack ? 'Más momentos de bienestar.' : 'Encontrá un momento para vos.'}
      />
      <EmptyState title={isPack ? 'Packs próximamente' : 'Tratamientos próximamente'}>
        <p>
          El catálogo estará disponible próximamente. Por ahora no hay información para mostrar.
        </p>
      </EmptyState>
    </section>
  );
}
