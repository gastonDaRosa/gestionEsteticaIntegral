import Button from '../../../components/ui/Button.jsx';

export default function NotFoundPage() {
  return (
    <section className="container page-section">
      <p className="eyebrow">404</p>
      <h1>Página no encontrada</h1>
      <p className="page-description">No encontramos la página que buscás.</p>
      <Button to="/">Volver al inicio</Button>
    </section>
  );
}
