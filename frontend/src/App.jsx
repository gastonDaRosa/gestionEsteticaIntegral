import { useHealthCheck } from './hooks/useHealthCheck.js';

export default function App() {
  const health = useHealthCheck();

  return (
    <main className="app-container">
      <header className="hero-card">
        <span className="badge">Estética &amp; Salud</span>
        <h1>Leniza Acuña</h1>
        <p className="subtitle">
          Gestión de Reservas, Pagos, Cuponeras y Fichas de Clientes
        </p>

        <div className="status-bar">
          <span>Estado del Backend (Spring Boot):</span>
          <strong className={health.status === 'UP' ? 'status-up' : 'status-offline'}>
            {health.status}
          </strong>
        </div>
      </header>
    </main>
  );
}
