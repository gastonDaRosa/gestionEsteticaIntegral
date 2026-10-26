import { Link } from 'react-router-dom';
import PageHeading from '../components/ui/PageHeading.jsx';
import GoogleSignInButton from '../components/auth/GoogleSignInButton.jsx';

export default function LoginPage() {
  return (
    <section className="container page-section">
      <PageHeading title="Ingresar" description="Accedé a tus reservas y cuponeras." />
      <GoogleSignInButton mode="signin" />
      <p>
        ¿Todavía no tenés cuenta? <Link to="/registrarse">Registrate</Link>
      </p>
    </section>
  );
}
