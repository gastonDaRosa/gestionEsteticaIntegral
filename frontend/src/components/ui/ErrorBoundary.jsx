import { Component } from 'react';
import { useLocation } from 'react-router-dom';

/**
 * Si un componente falla al dibujarse, React desmonta todo y la página queda en blanco.
 * Este límite captura el error, muestra una salida y se reinicia al cambiar de ruta.
 */
class Boundary extends Component {
  constructor(props) {
    super(props);
    this.state = { failed: false };
  }

  static getDerivedStateFromError() {
    return { failed: true };
  }

  componentDidCatch(error, info) {
    // Sin datos personales: solo el error técnico y la pila de componentes.
    console.error('Error de interfaz', error, info?.componentStack);
  }

  componentDidUpdate(previous) {
    if (this.state.failed && previous.resetKey !== this.props.resetKey) {
      this.setState({ failed: false });
    }
  }

  render() {
    if (!this.state.failed) return this.props.children;
    // Dentro de un layout ya existe <main>: se usa una sección para no anidarlo.
    const Wrapper = this.props.inline ? 'section' : 'main';
    return (
      <Wrapper className="container page-section error-fallback" role="alert">
        <h1>Algo salió mal</h1>
        <p>No pudimos mostrar esta pantalla. Tus datos no se perdieron.</p>
        <p>Probá de nuevo y, si el problema sigue, volvé al inicio.</p>
        <div className="error-fallback__actions">
          <button type="button" className="button button--primary"
            onClick={() => this.setState({ failed: false })}>Reintentar</button>
          <a className="button button--secondary" href="/">Ir al inicio</a>
        </div>
      </Wrapper>
    );
  }
}

export default function ErrorBoundary({ children, inline = false }) {
  const { pathname } = useLocation();
  return <Boundary resetKey={pathname} inline={inline}>{children}</Boundary>;
}
