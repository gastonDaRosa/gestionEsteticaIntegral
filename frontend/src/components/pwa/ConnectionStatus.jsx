import { useEffect, useState } from 'react';

/**
 * Con la app instalada se puede abrir sin internet: la interfaz carga desde la caché,
 * pero los datos no (no se guardan datos personales en el teléfono). Este aviso lo explica.
 */
export default function ConnectionStatus() {
  const [online, setOnline] = useState(() => typeof navigator === 'undefined' || navigator.onLine !== false);

  useEffect(() => {
    const goOnline = () => setOnline(true);
    const goOffline = () => setOnline(false);
    window.addEventListener('online', goOnline);
    window.addEventListener('offline', goOffline);
    return () => {
      window.removeEventListener('online', goOnline);
      window.removeEventListener('offline', goOffline);
    };
  }, []);

  if (online) return null;
  return (
    <div className="connection-status" role="status">
      <strong>Sin conexión.</strong> Podés ver la app, pero para consultar o guardar datos necesitás internet.
    </div>
  );
}
