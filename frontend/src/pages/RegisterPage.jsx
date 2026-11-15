import { Link, useLocation } from 'react-router-dom';
import PageHeading from '../components/ui/PageHeading.jsx';
import GoogleSignInButton from '../components/auth/GoogleSignInButton.jsx';
import LocalRegisterForm from '../components/auth/LocalRegisterForm.jsx';

export default function RegisterPage() {
  const location = useLocation();
  return (
    <section className="container page-section auth-page">
      <PageHeading title="Registrarse" description="Creá tu cuenta para reservar en línea." />
      <GoogleSignInButton mode="signup" />
      <p className="auth-divider">
        <span>o con tu email</span>
      </p>
      <LocalRegisterForm />
      <p className="auth-switch">
        ¿Ya tenés cuenta? <Link to={"/ingresar" + location.search}>Ingresá</Link>
      </p>
    </section>
  );
}
