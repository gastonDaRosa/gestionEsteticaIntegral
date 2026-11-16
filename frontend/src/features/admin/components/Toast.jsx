import { useEffect, useRef } from 'react';
import Icon from '../../../components/ui/Icon.jsx';

/**
 * Aviso breve de confirmación ("Turno aprobado"). Se anuncia a lectores de pantalla
 * con role="status", se cierra solo a los 5 segundos y también con su botón.
 * Los errores no usan este componente: quedan fijos hasta que la persona actúa.
 */
export default function Toast({ message, onDismiss, duration = 5000 }) {
  // Se guarda la función en una referencia para que el temporizador no se reinicie en cada render.
  const dismiss = useRef(onDismiss);
  useEffect(() => { dismiss.current = onDismiss; });
  useEffect(() => {
    if (!message) return undefined;
    const timer = setTimeout(() => dismiss.current(), duration);
    return () => clearTimeout(timer);
  }, [message, duration]);

  return (
    <div className="admin-toast-region" role="status" aria-live="polite">
      {message && <div className="admin-toast">
        <Icon name="check" size={18} />
        <span>{message}</span>
        <button type="button" className="icon-button" aria-label="Cerrar aviso" onClick={() => dismiss.current()}>
          <Icon name="close" size={16} />
        </button>
      </div>}
    </div>
  );
}
