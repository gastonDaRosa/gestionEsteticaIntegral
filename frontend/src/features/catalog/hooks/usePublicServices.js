import { getPublicServices } from '../../../api/catalogApi.js';
import useApi from '../../../hooks/useApi.js';

/** Tratamientos publicados. services es null mientras carga. */
export default function usePublicServices() {
  const { data, error, reload } = useApi(getPublicServices);
  return { services: data, error: Boolean(error), retry: reload };
}
