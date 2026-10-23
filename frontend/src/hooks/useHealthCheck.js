import { useEffect, useState } from 'react';
import { apiRequest } from '../api/httpClient.js';

/**
 * Hook personalizado para verificar la conexión con el backend Spring Boot.
 */
export function useHealthCheck() {
  const [health, setHealth] = useState({ status: 'CHECKING', system: '' });

  useEffect(() => {
    let isMounted = true;
    apiRequest('/health')
      .then((data) => {
        if (isMounted) {
          setHealth(data);
        }
      })
      .catch(() => {
        if (isMounted) {
          setHealth({ status: 'OFFLINE', system: 'Backend desconectado' });
        }
      });

    return () => {
      isMounted = false;
    };
  }, []);

  return health;
}
