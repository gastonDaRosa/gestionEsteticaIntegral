import Button from '../components/ui/Button.jsx';

const categories = [
  'Tratamientos faciales',
  'Tratamientos corporales',
  'Depilación',
  'Cuidado personal',
];

export default function HomePage() {
  return (
    <>
      <section className="home-hero">
        <div className="container hero-content">
          <p className="eyebrow">TU MOMENTO DE BIENESTAR</p>
          <h1>Belleza, salud y cuidado en un solo lugar</h1>
          <p>Te acompañamos en cada etapa con tratamientos personalizados y un trato cercano.</p>
          <div className="hero-actions">
            <Button to="/registrarse">Registrarse</Button>
            <Button to="/tratamientos" variant="secondary">
              Conocé los tratamientos <span aria-hidden="true">→</span>
            </Button>
          </div>
        </div>
      </section>
      <section className="container home-section" aria-labelledby="categories-title">
        <h2 id="categories-title">Elegí cómo querés cuidarte</h2>
        <div className="category-grid">
          {categories.map((category) => (
            <Button key={category} to="/tratamientos" variant="category">
              {category}
            </Button>
          ))}
        </div>
      </section>
      <section className="container wellbeing-section">
        <div className="wellbeing-card">
          <h2>
            Tu bienestar es
            <br />
            nuestra prioridad
          </h2>
          <p>
            Te ofrecemos un espacio seguro y sereno para que te sientas bien por dentro y por fuera.
          </p>
        </div>
      </section>
    </>
  );
}
