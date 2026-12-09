import { afterEach, describe, expect, it } from 'vitest';
import { restoreSpaPath } from './spaFallback.js';

afterEach(() => window.history.replaceState({}, '', '/'));

describe('Azure Storage SPA fallback', () => {
  it('restaura una ruta interna con sus parámetros antes de iniciar React', () => {
    const requested = '/reservas/223e4567-e89b-42d3-a456-426614174000/pago/retorno/aprobado?status=approved';
    window.history.replaceState({}, '', '/?__spa_path=' + encodeURIComponent(requested));

    expect(restoreSpaPath()).toBe(true);
    expect(window.location.pathname + window.location.search).toBe(requested);
  });

  it('ignora destinos externos o ausentes', () => {
    window.history.replaceState({}, '', '/?__spa_path=' + encodeURIComponent('//evil.example/path'));
    expect(restoreSpaPath()).toBe(false);
    expect(window.location.pathname).toBe('/');

    window.history.replaceState({}, '', '/');
    expect(restoreSpaPath()).toBe(false);
  });
});
