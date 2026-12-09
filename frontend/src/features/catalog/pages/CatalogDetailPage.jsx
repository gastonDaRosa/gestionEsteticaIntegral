import { Link, useParams } from 'react-router-dom';
import PageHeading from '../../../components/ui/PageHeading.jsx';
import EmptyState from '../../../components/ui/EmptyState.jsx';
import Icon from '../../../components/ui/Icon.jsx';
import TreatmentDetail from './TreatmentDetail.jsx';

export default function CatalogDetailPage({ kind }) {
  const isPack = kind === 'pack';
  const { id } = useParams();
  return (
    <section className={`container page-section client-page${isPack ? '' : ' client-page--wide'}`}>
      <Link className="back-link" to={isPack ? '/packs' : '/tratamientos'}>
        <Icon name="chevronLeft" size={16} />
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
