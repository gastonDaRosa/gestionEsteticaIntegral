import { Link } from 'react-router-dom';
import PageHeading from '../components/ui/PageHeading.jsx';
import GoogleSignInButton from '../components/auth/GoogleSignInButton.jsx';

export default function RegisterPage() {
  return (
    <section className="container page-section">
      <PageHeading title="Registrarse" description="Creá tu cuenta para reservar en línea." />
      <GoogleSignInButton mode="signup" />
      <p>
        ¿Ya tenés cuenta? <Link to="/ingresar">Ingresá</Link>
      </p>
    </section>
  );
}
