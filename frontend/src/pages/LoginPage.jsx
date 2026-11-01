import { Link } from 'react-router-dom';
import PageHeading from '../components/ui/PageHeading.jsx';
import GoogleSignInButton from '../components/auth/GoogleSignInButton.jsx';
import LocalLoginForm from '../components/auth/LocalLoginForm.jsx';

export default function LoginPage() {
  return (
    <section className="container page-section auth-page">
      <PageHeading title="Ingresar" description="Accedé a tus reservas y cuponeras." />
      <GoogleSignInButton mode="signin" />
      <p className="auth-divider">
        <span>o con tu email</span>
      </p>
      <LocalLoginForm />
      <p>
        ¿Todavía no tenés cuenta? <Link to="/registrarse">Registrate</Link>
      </p>
    </section>
  );
}
