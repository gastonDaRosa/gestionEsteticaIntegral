import { Link, useParams } from 'react-router-dom';
import PageHeading from '../components/ui/PageHeading.jsx';
import EmptyState from '../components/ui/EmptyState.jsx';
import TreatmentDetail from './TreatmentDetail.jsx';
import '../styles/catalog.css';

export default function CatalogDetailPage({ kind }) {
  const isPack = kind === 'pack';
  const { id } = useParams();
  return (
    <section className="container page-section">
      <Link className="back-link" to={isPack ? '/packs' : '/tratamientos'}>
        <span aria-hidden="true">← </span>
        {isPack ? 'Volver a packs' : 'Volver a tratamientos'}
      </Link>
      {!isPack ? <TreatmentDetail key={id} id={id} /> : <>
        <PageHeading title="Detalle de pack" description="Todo lo que incluye tu experiencia." />
        <EmptyState title="Información no disponible">
          <p>Todavía no podemos mostrar este detalle. Volvé al catálogo para continuar.</p>
        </EmptyState>
      </>}
    </section>
  );
}
