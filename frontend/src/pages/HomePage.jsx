import Button from '../components/ui/Button.jsx';
import ServicePreview from '../components/client/ServicePreview.jsx';

// Pasos reales de la reserva, en orden.
const steps = [
  ['Elegí el tratamiento', 'Ves duración, precio y seña antes de empezar.'],
  ['Elegí día y hora', 'Los días con lugar están marcados.'],
  ['Confirmá y pagá', 'Con Mercado Pago, transferencia o como lo permita el tratamiento.'],
];

export default function HomePage() {
  return (
    <>
      <section className="home-hero">
        <div className="container hero-content">
          <p className="eyebrow">TU MOMENTO DE BIENESTAR</p>
          <h1>Belleza, salud y cuidado en un solo lugar</h1>
          <p>Reservá tu turno en un minuto y te acompañamos en cada etapa con un trato cercano.</p>
          <div className="hero-actions">
            <Button to="/tratamientos">Reservar un turno</Button>
            <Button to="/registrarse" variant="secondary">Crear cuenta</Button>
          </div>
        </div>
      </section>
      <div className="container client-page home-body">
        <ServicePreview title="Tratamientos" limit={4} />
        <section className="how-it-works" aria-labelledby="how-title">
          <h2 id="how-title">Cómo reservar</h2>
          <ol>
            {steps.map(([title, text]) => <li key={title}><strong>{title}</strong><span>{text}</span></li>)}
          </ol>
        </section>
        <section className="wellbeing-card">
          <h2>Tu bienestar es<br />nuestra prioridad</h2>
          <p>Te ofrecemos un espacio seguro y sereno para que te sientas bien por dentro y por fuera.</p>
        </section>
      </div>
    </>
  );
}
